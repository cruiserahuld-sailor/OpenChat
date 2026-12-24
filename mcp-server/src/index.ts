import { createHash } from "node:crypto";
import { createMcpExpressApp } from "@modelcontextprotocol/express";
import { toNodeHandler } from "@modelcontextprotocol/node";
import { createMcpHandler, McpServer } from "@modelcontextprotocol/server";
import type { Request, Response, NextFunction } from "express";
import { rateLimit } from "express-rate-limit";
import * as z from "zod/v4";
import { hasValidBearerToken } from "./auth.js";
import { OpenChatClient } from "./openchat-client.js";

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
  const port = Number(process.env.PORT ?? "3333");
  const rateLimitPerMinute = Number(process.env.MCP_RATE_LIMIT_PER_MINUTE ?? "30");
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error("PORT is invalid.");
  if (!Number.isInteger(rateLimitPerMinute) || rateLimitPerMinute < 1) {
    throw new Error("MCP_RATE_LIMIT_PER_MINUTE is invalid.");
  }

  return { baseUrl: baseUrl.toString(), bearerToken, allowedHosts, botToken, port, rateLimitPerMinute };
}

const config = loadConfig();
// A stable per-bridge session key lets Laravel restore this single operator's
// conversation from its database after process restarts. Do not share the bearer
// secret with separate users; multi-operator isolation requires a different design.
const openChatSessionId = createHash("sha256")
  .update(`${config.botToken}:${config.bearerToken}`)
  .digest("hex");
const openchat = new OpenChatClient(config.baseUrl, config.botToken, openChatSessionId);

function buildMcpServer() {
  const server = new McpServer({
    name: "openchat-bridge",
    version: "0.1.0",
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

  return server;
}

const app = createMcpExpressApp({
  host: "0.0.0.0",
  allowedHosts: config.allowedHosts,
});

app.get("/healthz", (_req: Request, res: Response) => {
  res.status(200).json({ status: "ok", service: "openchat-mcp" });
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
  console.log(`OpenChat MCP server listening on port ${config.port} at /mcp`);
});
