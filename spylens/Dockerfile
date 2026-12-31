# SpyLens — moteur Python : extraction (US01-US04) + Machine Learning (US24, US25) (US31)
FROM python:3.12-slim
LABEL org.opencontainers.image.source="https://github.com/BasmaAlami-ing/spylens"

# libgomp1 : bibliothèque OpenMP nécessaire à XGBoost
RUN apt-get update \
 && apt-get install -y --no-install-recommends libgomp1 \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /app
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY spylens ./spylens
COPY models ./models
COPY sites.example.yaml ./

RUN useradd --system spylens
USER spylens
EXPOSE 8000
CMD ["uvicorn", "spylens.api:app", "--host", "0.0.0.0", "--port", "8000"]
