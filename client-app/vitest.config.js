import { defineConfig } from "vitest/config";

export default defineConfig({
    test: {
        include: ["e2e/**/*.test.js"],
        environment: "node",
        setupFiles: ["e2e/setup.js"],
        testTimeout: 30000,
        hookTimeout: 60000,
        fileParallelism: false,
        reporters: [
            "default",
            ["html", { outputDir: "../reports/e2e-html", singleFile: true }],
        ],
    },
});