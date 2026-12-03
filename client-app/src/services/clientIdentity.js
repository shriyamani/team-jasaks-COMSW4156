const CLIENT_ID_KEY = "room_booking_client_id";

/** Returns this instance's registered client ID, or null before registration. */
export function getClientId() {
  return localStorage.getItem(CLIENT_ID_KEY);
}

/** Saves the client ID issued by the service. */
export function setClientId(clientId) {
  localStorage.setItem(CLIENT_ID_KEY, clientId);
}