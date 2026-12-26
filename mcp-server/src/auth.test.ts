import assert from "node:assert/strict";
import test from "node:test";
import { hasValidBearerToken } from "./auth.js";

test("accepts the configured bearer token", () => {
  assert.equal(hasValidBearerToken("Bearer secret-value", "secret-value"), true);
});

test("rejects missing, malformed, and incorrect bearer tokens", () => {
  assert.equal(hasValidBearerToken(undefined, "secret-value"), false);
  assert.equal(hasValidBearerToken("Basic secret-value", "secret-value"), false);
  assert.equal(hasValidBearerToken("Bearer wrong", "secret-value"), false);
});
