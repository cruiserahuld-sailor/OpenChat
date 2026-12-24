type ChatbotInfo = {
  name: string;
};

type ChatReply = {
  reply: string;
  sources: unknown[];
};

export class OpenChatClient {
  private readonly baseUrl: URL;

  constructor(
    baseUrl: string,
    private readonly botToken: string,
    private readonly sessionId: string,
  ) {
    if (!/^[a-f0-9]{64}$/.test(sessionId)) {
      throw new Error("OpenChat session identifier must be a SHA-256 hex digest.");
    }
    this.baseUrl = new URL(baseUrl);
  }

  private endpoint(path: string): URL {
    return new URL(path.replace(/^\\//, ""), this.baseUrl.href.endsWith("/")
      ? this.baseUrl
      : new URL(this.baseUrl.href + "/"));
  }

  async getChatbotInfo(): Promise<ChatbotInfo> {
    const response = await fetch(this.endpoint("api/chat/init"), {
      method: "GET",
      headers: { "X-Bot-Token": this.botToken, Accept: "application/json" },
      signal: AbortSignal.timeout(15_000),
    });

    if (!response.ok) throw new Error("OpenChat chatbot lookup failed.");

    const payload = await response.json() as Record<string, unknown>;
    if (typeof payload.bot_name !== "string" || payload.bot_name.length === 0) {
      throw new Error("The configured OpenChat chatbot could not be verified.");
    }

    return { name: payload.bot_name };
  }

  async sendMessage(message: string): Promise<ChatReply> {
    const response = await fetch(
      this.endpoint(`chat/${encodeURIComponent(this.botToken)}/send-message`),
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json",
          "X-OpenChat-Session": this.sessionId,
        },
        // The Laravel backend restores context from its chatbot/session-scoped
        // history table. Sending an empty history also makes bridge restarts safe.
        body: JSON.stringify({ message, history: [], mode: "assistant" }),
        signal: AbortSignal.timeout(210_000),
      },
    );

    if (!response.ok) throw new Error("OpenChat could not process the message.");

    const payload = await response.json() as Record<string, unknown>;
    if (typeof payload.botReply !== "string") {
      throw new Error("OpenChat returned an unexpected chat response.");
    }

    return {
      reply: payload.botReply,
      sources: Array.isArray(payload.sources) ? payload.sources : [],
    };
  }
}
