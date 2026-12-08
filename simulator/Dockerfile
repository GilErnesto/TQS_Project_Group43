FROM python:3.15-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY config.py fleet.py publisher.py main.py ./
CMD ["python", "main.py"]
