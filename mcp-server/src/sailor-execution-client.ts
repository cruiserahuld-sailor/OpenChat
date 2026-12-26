export type JobLeadInput = {
  company: string;
  role: string;
  department?: string;
  cruise_line?: string;
  location?: string;
  source_url: string;
  apply_url?: string;
  employment_type?: string;
  compensation?: string;
  currency?: string;
  status?: "discovered" | "shortlisted" | "applied" | "interview" | "offer" | "rejected" | "withdrawn";
  requirements?: string[];
  notes?: string;
  last_verified_at?: string;
};

export type ApplicationPackInput = {
  job_lead_id: string;
  candidate_profile: string;
  relevant_experience: string;
  motivation: string;
};

export class SailorExecutionClient {
  private readonly baseUrl: URL;

  constructor(baseUrl: string, private readonly token: string) {
    this.baseUrl = new URL(baseUrl);
    const local = ["localhost", "127.0.0.1", "::1"].includes(this.baseUrl.hostname);
    if (this.baseUrl.protocol !== "https:" && !(local && this.baseUrl.protocol === "http:")) {
      throw new Error("Sailor One execution API must use HTTPS outside local development.");
    }
    if (token.length < 32) throw new Error("Sailor One execution token must contain at least 32 characters.");
  }

  private endpoint(path: string): URL {
    const base = this.baseUrl.href.endsWith("/") ? this.baseUrl : new URL(this.baseUrl.href + "/");
    return new URL(path.replace(/^\//, ""), base);
  }

  private async request(path: string, method = "GET", body?: unknown): Promise<unknown> {
    const response = await fetch(this.endpoint(path), {
      method,
      headers: {
        Authorization: `Bearer ${this.token}`,
        Accept: "application/json",
        ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      signal: AbortSignal.timeout(20_000),
    });

    const payload = await response.json().catch(() => ({})) as Record<string, unknown>;
    if (!response.ok) {
      const message = typeof payload.error === "string" ? payload.error : "Sailor One execution API request failed.";
      throw new Error(`Sailor One API (${response.status}): ${message}`);
    }
    return payload;
  }

  async listJobs(): Promise<unknown> {
    return this.request("api/sailor/v1/jobs");
  }

  async saveJob(input: JobLeadInput): Promise<unknown> {
    return this.request("api/sailor/v1/jobs", "POST", input);
  }

  async requestApplicationPack(input: ApplicationPackInput): Promise<unknown> {
    return this.request("api/sailor/v1/actions/application-pack", "POST", input);
  }

  async pendingActions(): Promise<unknown> {
    return this.request("api/sailor/v1/actions/pending");
  }

  async approveAction(id: string): Promise<unknown> {
    return this.request(`api/sailor/v1/actions/${encodeURIComponent(id)}/approve`, "POST", {});
  }

  async rejectAction(id: string): Promise<unknown> {
    return this.request(`api/sailor/v1/actions/${encodeURIComponent(id)}/reject`, "POST", {});
  }
}
