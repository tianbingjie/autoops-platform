FROM docker.io/library/python:3.13-slim
RUN apt-get update && apt-get install -y --no-install-recommends ansible-core openssh-client ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10002 --create-home runner
WORKDIR /app
COPY autoops_runner.py /app/autoops_runner.py
RUN chmod 0555 /app/autoops_runner.py && mkdir -p /work && chown runner:runner /work
USER 10002
WORKDIR /work
ENTRYPOINT ["python3","/app/autoops_runner.py"]
