<div align="center">
  <img src="src/main/webapp/content/images/logo-svu.svg" alt="SVU Logo" width="200"/>
  <h1>Sistema de Ventanilla Única (SVU)</h1>
  <p><strong>Management system for PQRS (Peticiones, Quejas, Reclamos y Sugerencias) at the Technological Institute of Putumayo.</strong></p>
</div>

---

## Introduction

The **Sistema de Ventanilla Única (SVU)** is a centralized platform designed to streamline and manage the lifecycle of citizen requests (PQRS) at the UniPutumayo. Built with a focus on transparency, efficiency, and traceability, it allows both citizens and administrative staff to interact seamlessly.

This project is built using the **JHipster** platform, leveraging **Spring Boot** for the backend, **Vue.js** for the frontend, and **MongoDB** as the primary data store.

---

## Setup & Development

### 1. Local Setup (Without Docker)

To run the application locally, ensure you have the following installed:

- **Java 17**
- **Node.js 20+**
- **MongoDB** (Running locally or accessible via URI)

#### Step-by-Step Instructions:

1. **Clone the repository:**

   ```bash
   git clone <repository-url>
   cd svu
   ```

2. **Configure Environment Variables:**
   The application requires several environment variables for security, mail, and external APIs.

   - Copy `src/main/resources/.env.example` to `src/main/resources/.env` (or set them in your environment).
   - Fill in the required values:
     - `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD`: For email notifications.
     - `JHIPSTER_SECURITY_AUTHENTICATION_JWT_BASE64_SECRET`: Your JWT signing key.
     - `GOOGLE_RECAPTCHA_SECRET_KEY`: For bot protection.
     - `SVU_AI_BASE_URL`: Optional private endpoint for [office suggestions](#svu-ai-office-suggestions).
     - `SVU_SECURE_ATTACHMENT_WRITERS_ENABLED`: Enables secure attachment operations and defaults to `true`. When enabled, `SVU_ATTACHMENT_OPERATION_SECRET` is required. Setting this to `false` makes protected attachment and multipart response endpoints return HTTP 503.
     - `SVU_ATTACHMENT_OPERATION_SECRET`: Required when secure attachment writers are enabled (the default). Set a stable secret of at least 32 characters through the deployment secret manager; use the same value across application instances and do not commit it. Startup fails when secure writers are enabled without a valid value. Configure reverse proxies and access logs to omit the `X-Citizen-Access-Token` header.

   2\.1. **PQRSD report configuration**

   Set these environment variables before starting the Spring Boot backend to enable Word downloads and report saving.

   | Variable                                  | Purpose                                                                             |
   | ----------------------------------------- | ----------------------------------------------------------------------------------- |
   | `SVU_PQRS_STATISTICS_RECEIPT_ACTIVE_KID`  | ID of the key used to sign new preview receipts, such as `v1`.                      |
   | `SVU_PQRS_STATISTICS_RECEIPT_KEYS`        | Signing keys in `key-id:base64` format. Include the key that matches the active ID. |
   | `SVU_PQRS_STATISTICS_RECEIPT_TTL_MINUTES` | Optional receipt lifetime in minutes. Accepts 1–60 and defaults to 30.              |

   Generate a dedicated signing key with `openssl rand -base64 32` and configure it as `v1:<generated-key>`. Use a key distinct from the JWT secret. Store it in the deployment configuration and reuse it across backend restarts and instances.

   After starting the backend, generate a new preview in **Informes de gestión PQRSD**. A signed preview enables **Descargar Word** and **Guardar informe**. Saved reports are available under **Mis informes / historial**.

3. **Install Dependencies:**

   ```bash
   ./npmw install
   ```

4. **If you don't have MongoDB installed locally, you can start it using Docker:**

   ```bash
    docker compose -f src/main/docker/mongodb-dev.yml up -d
   ```

5. **Set the path for attachments `/www/var/svu/uploads`**

   ```bash
    sudo mkdir -p /var/www/svu/uploads
    sudo chown -R $USER:$USER /var/www/svu/uploads
    sudo chmod -R 755 /var/www/svu/uploads
   ```

6. **Run the Backend (Spring Boot):**
   In one terminal, run:

   ```bash
   ./mvnw
   ```

7. **Run the Frontend (Vue.js SPA):**
   In another terminal, run:
   ```bash
   ./npmw start
   ```
   The application will be available at `http://localhost:9000` (with hot-reload) or `http://localhost:8080`.

### 2. PWA Support

JHipster ships with PWA (Progressive Web App) support, which is turned off by default. To enable it, uncomment the service worker registration in `src/main/webapp/index.html`:

```html
<script>
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./service-worker.js').then(function () {
      console.log('Service Worker Registered');
    });
  }
</script>
```

---

## Building for Production

### Packaging as JAR

To build the final optimized JAR for production:

```bash
./mvnw -Pprod clean verify
```

This will concatenate and minify client CSS and JS files. To run the resulting JAR:

```bash
java -jar target/*.jar
```

### Packaging as WAR

To package as a WAR for deployment to an application server:

```bash
./mvnw -Pprod,war clean verify
```

---

## Setup with Docker

You can run the entire stack (Application + Database) using Docker Compose.

1. **Build the application image:**

   ```bash
   ./mvnw -Pprod verify jib:dockerBuild
   ```

2. **Create the shared network once and launch the stack:**
   ```bash
   docker network inspect svu-ai-internal >/dev/null 2>&1 || docker network create svu-ai-internal
   docker compose -f src/main/docker/app.yml up -d
   ```

---

## SVU AI office suggestions

In a PQRSD case, Ventanilla and administrators can open **Pedir oficina**, select one of up to three ranked suggestions, and confirm the assignment. When the model is unavailable or no label matches an office in the SVU directory, **Elegir una oficina manualmente** opens the existing edit form. SVU sends only the case title and description to the private prediction API. The model version and review flag are available in the suggestion response.

For development, set `SVU_AI_BASE_URL=http://127.0.0.1:8000` in the Spring process environment when the API is published on the same host. Leave it empty to disable suggestions. The default connection and read timeouts are 1 and 5 seconds, respectively.

### VM infrastructure and release order

Both release workflows run on the same Docker VM. SVU owns the shared network's creation. Docker Compose uses it as an external network, so redeploying the SVU stack preserves it. MongoDB stays on the default Compose network.

```mermaid
flowchart TD
    svuRelease["1. SVU release"] -->|"Creates if missing"| shared
    svuRelease -->|"Deploys with Compose"| app
    aiRelease["2. svu-ai-deploy release"] -->|"Deploys after SVU on a new VM"| ai
    subgraph vm["Docker VM"]
        shared["Shared network svu-ai-internal"]
        app["SVU backend"]
        ai["SVU AI API at svu-ai:8000"]
        mongo["MongoDB"]
        app -->|"Prediction requests"| shared
        shared --> ai
        app -->|"Default Compose network"| mongo
    end
```

On a new VM, deploy in this order:

1. In the `CusmaLinux/svu` Actions repository variables, set `SVU_AI_BASE_URL=http://svu-ai:8000`. Publish the SVU release and wait for its workflow to finish. It creates `svu-ai-internal` if needed before starting Compose.
2. Publish the release in `svu-ai-deploy`. Its workflow connects the inference container to the existing network with the alias `svu-ai` and verifies inference through that alias.

Later releases reuse the shared network. Manual office assignment is available while the inference API is starting or unavailable.

Optionally set `SVU_AI_CONNECT_TIMEOUT_MS` and `SVU_AI_READ_TIMEOUT_MS` to positive integers in milliseconds. The SVU release workflow writes all three settings to `/opt/svu/.env`, which Compose passes to the application. After deploying, check the service from the Java container using its configured URL:

```bash
cd /opt/svu
docker compose -f app.yml exec -T app sh -c 'curl -fsS "${SVU_AI_BASE_URL%/}/health"'
```

## Environments

| Environment     | Purpose                        | URL / Access                                                      |
| --------------- | ------------------------------ | ----------------------------------------------------------------- |
| **Development** | Local development and testing. | `http://localhost:9000` (Frontend), `http://localhost:8080` (API) |
| **Production**  | Live system for end users.     | [https://svu.keliumju.com](https://svu.keliumju.com)              |

---

## Testing

Verification is a key part of our development lifecycle.

### API (Backend) Testing

We use **JUnit** for unit and integration testing.

```bash
./mvnw verify
```

### Webapp (SPA) Testing

We use **Vitest** for frontend unit testing.

```bash
npm test
```

---

## Code Quality & CI

We maintain high code quality standards using **SonarQube**. Every Pull Request and push to the `main` branch triggers an automated analysis in our CI pipeline (GitHub Actions).

### Local Sonar Analysis

To analyze code quality locally:

1. **Start the Sonar server:**
   ```bash
   docker compose -f src/main/docker/sonar.yml up -d
   ```
2. **Run the analysis:**
   ```bash
   ./mvnw initialize sonar:sonar -Dsonar.login=admin -Dsonar.password=admin
   ```
   _Note: Access the UI at http://localhost:9001_

### Cloud Integration

- **SonarCloud Organization:** `cusmalinux`
- **Project Key:** `CusmaLinux_svu`

---

## Contributing

We welcome contributions! Please read our [CONTRIBUTING.md](CONTRIBUTING.md) for details on our workflow, commit conventions (Trunk-Based Development), and how to set up your environment (SSH/GPG keys).

---

## License

This project is licensed under the terms specified in the [package.json](package.json) file.
