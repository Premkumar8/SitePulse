# Pinned to the Playwright version in requirements.txt. Verify this tag exists before building.
FROM mcr.microsoft.com/playwright/python:v1.49.1-jammy

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY inspector ./inspector
COPY tests ./tests

# Run as the non-root user shipped in the Playwright image.
USER pwuser
EXPOSE 8080
CMD ["uvicorn", "inspector.api:app", "--host", "0.0.0.0", "--port", "8080"]
