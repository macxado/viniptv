FROM python:3.13-alpine
RUN pip install --no-cache-dir cryptography
COPY cuenta.py /app/
COPY web /app/web
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
USER 1000:1000
CMD ["python", "/app/cuenta.py"]
