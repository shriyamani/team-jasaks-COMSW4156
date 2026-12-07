import { CLIENT_NAME, getClientId, setClientId } from "./clientIdentity";

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");

// Only needed when the service was started with an API key (the cloud service).
const API_KEY = import.meta.env.VITE_API_KEY;

/** Start of the service's 401 message for a client ID it doesn't know. */
const UNKNOWN_CLIENT = "Unknown client";

/** Sends one request with the currently saved client ID. */
function send(endpoint, options) {
  const clientId = getClientId();
  return fetch(`${API_BASE_URL}${endpoint}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(clientId ? { "X-Client-ID": clientId } : {}),
      ...(API_KEY ? { "X-API-Key": API_KEY } : {}),
      ...options.headers,
    },
  });
}

/** True when the service rejected the saved client ID as unregistered. */
async function isUnknownClient(response) {
  if (response.status !== 401) {
    return false;
  }
  // Read a copy, so the original body can still be read for the error message.
  const body = await response.clone().text();
  return body.includes(UNKNOWN_CLIENT);
}

/** Registers this instance again and saves the new ID. Returns true on success. */
async function registerAgain() {
  const response = await fetch(`${API_BASE_URL}/api/clients`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      ...(API_KEY ? { "X-API-Key": API_KEY } : {}),
    },
    body: JSON.stringify({ name: CLIENT_NAME }),
  });
  if (!response.ok) {
    return false;
  }
  const { clientId } = await response.json();
  setClientId(clientId);
  return true;
}

export async function apiRequest(endpoint, options = {}) {
  let response = await send(endpoint, options);

  // The saved ID can stop being valid, e.g. after the service's database is
  // reset or the client is pointed at a different server. Register again and
  // retry once, instead of failing every reservation request from now on.
  if (await isUnknownClient(response) && await registerAgain()) {
    response = await send(endpoint, options);
  }

  if (!response.ok) {
    const contentType = response.headers.get("content-type") || "";
    let errorMessage = `Request failed: ${response.status}`;

    if (contentType.includes("json")) {
      const problem = await response.json();
      errorMessage = problem.detail || problem.message || problem.title || errorMessage;
    } else {
      const responseText = await response.text();
      if (responseText) {
        errorMessage = responseText;
      }
    }

    throw new Error(errorMessage);
  }

  if (response.status === 204) {
    return null;
  }

  const contentType = response.headers.get("content-type");

  if (contentType?.includes("application/json")) {
    return response.json();
  }

  return null;
}