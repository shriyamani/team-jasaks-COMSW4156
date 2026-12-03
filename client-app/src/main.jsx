import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App";
import "./index.css";
import { ensureClientId } from "./services/clientService";

// Register this client instance with the service (once), then start the app.
ensureClientId()
    .catch((err) => console.error("Client registration failed:", err))
    .finally(() => {
        ReactDOM.createRoot(document.getElementById("root")).render(
            <React.StrictMode>
                <App />
            </React.StrictMode>
        );
    });