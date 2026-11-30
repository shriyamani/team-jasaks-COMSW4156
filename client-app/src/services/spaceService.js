import { apiRequest } from "./apiClient";

export function getSpaces(placeId) {
  const query = placeId
    ? `?placeId=${encodeURIComponent(placeId)}`
    : "";

  return apiRequest(`/api/spaces${query}`);
}

export async function searchSpaces(params) {
  const query = new URLSearchParams(params);
  const results = await apiRequest(`/api/spaces/search?${query.toString()}`);

  return results.map((result) => ({
    ...result.request,
    estPrice: result.estPrice,
  }));
}