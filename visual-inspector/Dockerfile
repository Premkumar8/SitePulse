# Pinned to the Playwright version in requirements.txt. Verify this tag exists before building.
FROM mcr.microsoft.com/playwright/python:v1.49.1-jammy

# Tamil, Hindi and emoji. Without these fonts, screenshots of such pages show empty boxes.
RUN apt-get update && apt-get install -y --no-install-recommends fonts-noto-core fonts-noto-color-emoji && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY inspector ./inspector
COPY tests ./tests

# Run as the non-root user shipped in the Playwright image.
USER pwuser
EXPOSE 8080
# Serves the MCP connector at /mcp. Put it behind HTTPS (for example Caddy) before connecting Claude.
CMD ["uvicorn", "inspector.mcp_server:app", "--host", "0.0.0.0", "--port", "8080"]
