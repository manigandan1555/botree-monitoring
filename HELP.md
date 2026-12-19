# Monitoring Service

## Overview
This Spring Boot application acts as a backend module for monitoring system health, application metrics, and service availability. It provides RESTful APIs and integrations for real-time status checks, alerts, and reporting.

---

## Features
- **Health Monitoring**: Tracks application uptime, performance, and resource utilization.
- **API Endpoints**: Exposes endpoints for health checks, metrics, and alert configurations.
- **Validation**: Ensures accurate and consistent monitoring data.
- **Security**: Implements authentication and authorization for sensitive monitoring data.
- **Integration Ready**: Compatible with Prometheus, Grafana, and other monitoring tools.

---

## Getting Started

### Tech Stack
1. Java 17 or above
2. Gradle 8.2.1 or above
3. Spring Boot 3.1.3
4. MySQL 8.0.33
5. AWS SDK 1.12.470

---

### Installation

1. Clone the repository:
```bash
git clone https://git-codecommit.ap-south-1.amazonaws.com/v1/repos/monitoring-alerts-service
```

2. Navigate to the project directory:
```bash
cd monitoring-alerts-service
```

3. Build the project using Gradle:
```bash
chmod +x gradlew
./gradlew clean build -Dorg.gradle.java.home=/usr/lib/jvm/java-17-openjdk-amd64 -x test
```

4. Run the application:
```bash
./gradlew bootRun
```

---

## Configuration
- **Application Properties**:
  Located at:
  ```bash
  monitoring-alerts-service/config/application.properties or application.yml
  ```
- **Database**:
  Configure DB connection details in the properties file.
- **Alert Settings**:
  Define thresholds and notification channels in `alert-config.yml`.

---

## API Documentation
**Base URL:**
```bash
http://localhost:8080/monitor
```

### Key Endpoints
- **GET /health** → Returns application health status.
- **GET /metrics** → Provides system metrics (CPU, memory, etc.).
- **GET /version** → Retrieves service version info.

Example Response:
```json
{
  "serviceName": "Monitoring Service",
  "version": "1.0.0",
  "status": "UP"
}
```
sudo systemctl daemon-reexec
sudo systemctl daemon-reload
---

## Demo
Integration with Grafana dashboards and Prometheus scrapers is supported.

---

🚀 Available Actuator Endpoints After This
```
| Endpoint        | URL Example                                     |
| --------------- | ----------------------------------------------- |
| Health          | `http://localhost:8080/actuator/health`         |
| Info            | `http://localhost:8080/actuator/info`           |
| Metrics         | `http://localhost:8080/actuator/metrics`        |
| Beans           | `http://localhost:8080/actuator/beans`          |
| Scheduled Tasks | `http://localhost:8080/actuator/scheduledtasks` |
| Mappings        | `http://localhost:8080/actuator/mappings`       |
```
---

## License
© BOTREE SOFTWARE INTERNATIONAL PVT LTD. All Rights Reserved.

---

## Contact
For queries, reach out to **DevOps Team** at [support@botree.co.in].

## Flow Diagram: JVM OOM → Heap Dump → Upload → Restart → Alerts

                ┌──────────────────────────┐
                │   Spring Boot JVM App    │
                │ (DMS Monitoring Service)│
                └────────────┬────────────┘
                             │
                             │ JVM runs out of memory
                             ▼
                ┌──────────────────────────┐
                │ OutOfMemoryError / OOM  │
                │ HeapDump written to disk │
                │ (XX:+HeapDumpOnOOM)     │
                └────────────┬────────────┘
                             │
                             │ JVM exits automatically
                             ▼
                ┌──────────────────────────┐
                │    systemd service       │
                │   (dms-monitoring)       │
                │ Detects failure (OnFailure/Restart)│
                └────────────┬────────────┘
                             │
                             │ Trigger
                             ▼
                ┌──────────────────────────┐
                │ Heap-dump Upload Script  │
                │ /usr/local/bin/upload-heapdump.sh │
                │  - Uploads to S3 / NFS   │
                │  - Moves to archive dir  │
                └────────────┬────────────┘
                             │
                             │ Upload done
                             ▼
                ┌──────────────────────────┐
                │ systemd restarts JVM App │
                │ (self-healing)           │
                └────────────┬────────────┘
                             │
                             │ Notify
                             ▼
                ┌──────────────────────────┐
                │ Teams / Slack Alert      │
                │ (ExecStartPost / OnFailure) │
                └──────────────────────────┘

