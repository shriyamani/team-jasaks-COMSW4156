import { apiRequest } from "./apiClient";
import { getClientId, setClientId } from "./clientIdentity";

/** Name this client program registers under. */
const CLIENT_NAME = "SpaceBook Web Client";

export function registerClient(name) {
  return apiRequest("/api/clients", {
    method: "POST",
    body: JSON.stringify({ name }),
  });
}

/**
 * Registers this client instance with the service the first time it runs,
 * then reuses the saved ID on later runs.
 */
export async function ensureClientId() {
  const existing = getClientId();
  if (existing) {
    return existing;
  }
  const { clientId } = await registerClient(CLIENT_NAME);
  setClientId(clientId);
  return clientId;
}