FROM python:3.15-slim
RUN useradd --system --no-create-home app
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY config.py fleet.py publisher.py main.py ./
USER app
CMD ["python", "main.py"]
