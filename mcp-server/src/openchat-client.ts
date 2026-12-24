type ChatbotInfo = {
  name: string;
};

type ChatReply = {
  reply: string;
  sources: unknown[];
};

export class OpenChatClient {
  private cookie?: string;
  private readonly history: string[] = [];
  private readonly baseUrl: URL;

  constructor(
    baseUrl: string,
    private readonly botToken: string,
  ) {
    this.baseUrl = new URL(baseUrl);
  }

  private endpoint(path: string): URL {
    return new URL(path.replace(/^\//, ""), this.baseUrl.href.endsWith("/")
      ? this.baseUrl
      : new URL(this.baseUrl.href + "/"));
  }

  private async ensureBrowserSession(): Promise<void> {
    if (this.cookie) return;

    const response = await fetch(this.endpoint(`chat/${encodeURIComponent(this.botToken)}`), {
      redirect: "manual",
      signal: AbortSignal.timeout(15_000),
    });

    if (!response.ok) {
      throw new Error("OpenChat could not initialise a chatbot session.");
    }

    const setCookies = response.headers.getSetCookie?.() ?? [];
    const chatbotCookie = setCookies.find((value) => value.startsWith("chatbot_=") || /chatbot_[^=]+=/.test(value));

    if (!chatbotCookie) {
      throw new Error("OpenChat did not issue the expected chat session cookie.");
    }

    this.cookie = chatbotCookie.split(";", 1)[0];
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
    await this.ensureBrowserSession();

    const response = await fetch(
      this.endpoint(`chat/${encodeURIComponent(this.botToken)}/send-message`),
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json",
          Cookie: this.cookie!,
        },
        body: JSON.stringify({ message, history: this.history, mode: "assistant" }),
        signal: AbortSignal.timeout(210_000),
      },
    );

    if (!response.ok) throw new Error("OpenChat could not process the message.");

    const payload = await response.json() as Record<string, unknown>;
    if (typeof payload.botReply !== "string") {
      throw new Error("OpenChat returned an unexpected chat response.");
    }

    // Keep the most recent turns available to the LLM. The bridge is intentionally
    // single-operator today, so this history belongs to its one configured chat session.
    this.history.push(`Human: ${message}`, `Assistant: ${payload.botReply}`);
    if (this.history.length > 40) this.history.splice(0, this.history.length - 40);

    return {
      reply: payload.botReply,
      sources: Array.isArray(payload.sources) ? payload.sources : [],
    };
  }
}
