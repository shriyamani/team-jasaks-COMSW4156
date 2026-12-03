import { apiRequest } from "./apiClient";

export function registerBooker({ bookerId, name }) {
  return apiRequest("/api/bookers", {
    method: "POST",
    body: JSON.stringify({ bookerId, name }),
  });
}

export function getBooker(bookerId) {
  return apiRequest(`/api/bookers/${encodeURIComponent(bookerId)}`);
}
