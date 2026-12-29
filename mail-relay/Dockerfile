FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt \
    && install -d -m 0700 -o 10001 -g 10001 /data \
    && touch /data/.keep
COPY mail_to_webhook.py service.py ./
COPY templates/ ./templates/
COPY static/ ./static/
USER 10001:10001
EXPOSE 8080
CMD ["python", "service.py", "--host", "0.0.0.0", "--data-dir", "/data"]
