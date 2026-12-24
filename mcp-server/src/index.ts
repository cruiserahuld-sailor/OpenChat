import { createHash } from "node:crypto";
import { createMcpExpressApp } from "@modelcontextprotocol/express";
import { toNodeHandler } from "@modelcontextprotocol/node";
import { createMcpHandler, McpServer } from "@modelcontextprotocol/server";
import type { Request, Response, NextFunction } from "express";
import { rateLimit } from "express-rate-limit";
import * as z from "zod/v4";
import { hasValidBearerToken } from "./auth.js";
import { OpenChatClient } from "./openchat-client.js";
import { SailorExecutionClient } from "./sailor-execution-client.js";

function requiredEnv(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Missing required environment variable: ${name}`);
  return value;
}

function loadConfig() {
  const baseUrl = new URL(requiredEnv("OPENCHAT_BASE_URL"));
  const isLocal = ["localhost", "127.0.0.1", "::1"].includes(baseUrl.hostname);
  if (baseUrl.protocol !== "https:" && !(isLocal && baseUrl.protocol === "http:")) {
    throw new Error("OPENCHAT_BASE_URL must use HTTPS outside local development.");
  }

  const bearerToken = requiredEnv("MCP_BEARER_TOKEN");
  if (bearerToken.length < 32) {
    throw new Error("MCP_BEARER_TOKEN must contain at least 32 characters.");
  }

  const allowedHosts = requiredEnv("MCP_ALLOWED_HOSTS")
    .split(",")
    .map((host) => host.trim().toLowerCase())
    .filter(Boolean);
  if (allowedHosts.length === 0) throw new Error("MCP_ALLOWED_HOSTS must contain at least one hostname.");

  const botToken = requiredEnv("OPENCHAT_BOT_TOKEN");
  const executionBaseUrl = process.env.SAILOR_EXECUTION_BASE_URL?.trim() ?? "";
  const executionToken = process.env.SAILOR_EXECUTION_TOKEN?.trim() ?? "";
  if (Boolean(executionBaseUrl) !== Boolean(executionToken)) {
    throw new Error("Set both SAILOR_EXECUTION_BASE_URL and SAILOR_EXECUTION_TOKEN to enable execution tools.");
  }
  if (executionToken && executionToken.length < 32) {
    throw new Error("SAILOR_EXECUTION_TOKEN must contain at least 32 characters.");
  }

  const port = Number(process.env.PORT ?? "3333");
  const rateLimitPerMinute = Number(process.env.MCP_RATE_LIMIT_PER_MINUTE ?? "30");
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error("PORT is invalid.");
  if (!Number.isInteger(rateLimitPerMinute) || rateLimitPerMinute < 1) {
    throw new Error("MCP_RATE_LIMIT_PER_MINUTE is invalid.");
  }

  return {
    baseUrl: baseUrl.toString(),
    bearerToken,
    allowedHosts,
    botToken,
    port,
    rateLimitPerMinute,
    executionBaseUrl,
    executionToken,
  };
}

const config = loadConfig();
// A stable per-bridge session key lets Laravel restore this single operator's
// conversation from its database after process restarts. Do not share the bearer
// secret with separate users; multi-operator isolation requires a different design.
const openChatSessionId = createHash("sha256")
  .update(`${config.botToken}:${config.bearerToken}`)
  .digest("hex");
const openchat = new OpenChatClient(config.baseUrl, config.botToken, openChatSessionId);
const sailorExecution = config.executionBaseUrl
  ? new SailorExecutionClient(config.executionBaseUrl, config.executionToken)
  : null;

function buildMcpServer() {
  const server = new McpServer({
    name: "sailor-one",
    version: "0.2.0",
  });

  server.registerTool(
    "get_chatbot_info",
    {
      title: "Get OpenChat chatbot information",
      description: "Returns the name of the one OpenChat chatbot configured for this connection.",
      inputSchema: z.object({}),
      annotations: {
        readOnlyHint: true,
        destructiveHint: false,
        openWorldHint: false,
      },
    },
    async () => {
      try {
        const info = await openchat.getChatbotInfo();
        return {
          content: [{ type: "text", text: JSON.stringify(info) }],
          structuredContent: info,
        };
      } catch {
        return { content: [{ type: "text", text: "Unable to retrieve the configured OpenChat chatbot." }], isError: true };
      }
    },
  );

  server.registerTool(
    "send_chat_message",
    {
      title: "Send a message to OpenChat",
      description: "Sends a message to the configured OpenChat chatbot and returns its reply and source references.",
      inputSchema: z.object({
        message: z.string().trim().min(1).max(4000).describe("The message to send to the configured chatbot."),
      }),
      annotations: {
        readOnlyHint: false,
        destructiveHint: false,
        openWorldHint: true,
      },
    },
    async ({ message }) => {
      try {
        const result = await openchat.sendMessage(message);
        return {
          content: [{ type: "text", text: JSON.stringify(result) }],
          structuredContent: result,
        };
      } catch {
        return { content: [{ type: "text", text: "OpenChat could not complete that message. Check the app connection and try again." }], isError: true };
      }
    },
  );

  if (sailorExecution) {
    server.registerTool(
      "list_cruise_job_leads",
      {
        title: "List cruise job leads",
        description: "Read the private Sailor One cruise recruitment tracker.",
        inputSchema: z.object({}),
        annotations: { readOnlyHint: true, destructiveHint: false, openWorldHint: false },
      },
      async () => {
        try {
          const result = await sailorExecution.listJobs();
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "Could not read the Sailor One job tracker." }], isError: true };
        }
      },
    );

    server.registerTool(
      "save_cruise_job_lead",
      {
        title: "Save cruise job lead",
        description: "Save or update a verified cruise job lead in the private tracker. Use official source and application URLs; never invent a listing.",
        inputSchema: z.object({
          company: z.string().trim().min(1).max(180),
          role: z.string().trim().min(1).max(180),
          department: z.string().max(120).optional(),
          cruise_line: z.string().max(180).optional(),
          location: z.string().max(180).optional(),
          source_url: z.string().url().max(2048),
          apply_url: z.string().url().max(2048).optional(),
          employment_type: z.string().max(80).optional(),
          compensation: z.string().max(120).optional(),
          currency: z.string().max(8).optional(),
          status: z.enum(["discovered", "shortlisted", "applied", "interview", "offer", "rejected", "withdrawn"]).optional(),
          requirements: z.array(z.string().max(500)).max(40).optional(),
          notes: z.string().max(5000).optional(),
          last_verified_at: z.string().datetime().optional(),
        }),
        annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: true },
      },
      async (input) => {
        try {
          const result = await sailorExecution.saveJob(input);
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "Could not save this job lead. Verify the source and tracker connection." }], isError: true };
        }
      },
    );

    server.registerTool(
      "request_application_pack",
      {
        title: "Request an application pack",
        description: "Create a pending approval request for a tailored application draft. This does not send or submit anything.",
        inputSchema: z.object({
          job_lead_id: z.string().uuid(),
          candidate_profile: z.string().trim().min(30).max(5000).describe("Only confirmed candidate facts."),
          relevant_experience: z.string().trim().min(10).max(3000).describe("Only truthful, evidenced experience."),
          motivation: z.string().trim().min(10).max(2000),
        }),
        annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
      },
      async (input) => {
        try {
          const result = await sailorExecution.requestApplicationPack(input);
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "Could not create the application-pack approval request." }], isError: true };
        }
      },
    );

    server.registerTool(
      "list_pending_sailor_actions",
      {
        title: "List pending Sailor One approvals",
        description: "Read actions waiting for the owner's explicit approval.",
        inputSchema: z.object({}),
        annotations: { readOnlyHint: true, destructiveHint: false, openWorldHint: false },
      },
      async () => {
        try {
          const result = await sailorExecution.pendingActions();
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "Could not read pending Sailor One approvals." }], isError: true };
        }
      },
    );

    server.registerTool(
      "approve_sailor_action",
      {
        title: "Approve a Sailor One action",
        description: "Execute the specifically identified pending action only after the owner explicitly says to approve that action. Currently this only generates a local application draft; it never sends or submits it.",
        inputSchema: z.object({ action_id: z.string().uuid() }),
        annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
      },
      async ({ action_id }) => {
        try {
          const result = await sailorExecution.approveAction(action_id);
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "The action could not be approved or executed. Check its current status." }], isError: true };
        }
      },
    );

    server.registerTool(
      "reject_sailor_action",
      {
        title: "Reject a Sailor One action",
        description: "Reject a pending action at the owner's explicit request.",
        inputSchema: z.object({ action_id: z.string().uuid() }),
        annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
      },
      async ({ action_id }) => {
        try {
          const result = await sailorExecution.rejectAction(action_id);
          return { content: [{ type: "text", text: JSON.stringify(result) }], structuredContent: result };
        } catch {
          return { content: [{ type: "text", text: "The action could not be rejected. Check its current status." }], isError: true };
        }
      },
    );
  }

  return server;
}

const app = createMcpExpressApp({
  host: "0.0.0.0",
  allowedHosts: config.allowedHosts,
});

app.get("/healthz", (_req: Request, res: Response) => {
  res.status(200).json({ status: "ok", service: "sailor-one-mcp" });
});

app.use(
  "/mcp",
  rateLimit({
    windowMs: 60_000,
    limit: config.rateLimitPerMinute,
    standardHeaders: "draft-8",
    legacyHeaders: false,
  }),
);

const authenticate = (req: Request, res: Response, next: NextFunction) => {
  if (!hasValidBearerToken(req.header("authorization"), config.bearerToken)) {
    res.setHeader("WWW-Authenticate", "Bearer");
    res.status(401).json({ error: "Unauthorized" });
    return;
  }
  next();
};

const mcpHandler = toNodeHandler(createMcpHandler(buildMcpServer));
app.all("/mcp", authenticate, (req, res) => {
  void mcpHandler(req, res, req.body);
});

app.listen(config.port, "0.0.0.0", () => {
  console.log(`Sailor One MCP server listening on port ${config.port} at /mcp`);
});
