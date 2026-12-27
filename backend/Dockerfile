FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY sitepulse ./sitepulse
RUN useradd --create-home app && mkdir /data && chown app /data
USER app
ENV SITEPULSE_DB=/data/sitepulse.db SITEPULSE_DATA=/data
EXPOSE 8090
HEALTHCHECK --interval=60s --timeout=5s CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8090/health', timeout=4)"
# One worker only: this process owns the scheduler.
CMD ["uvicorn", "sitepulse.main:app", "--host", "0.0.0.0", "--port", "8090", "--workers", "1"]
