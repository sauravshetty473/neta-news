# NetaNews — Politician Trending Dashboard

An end-to-end event-streaming pipeline that answers one question: **what's trending for a politician right now?** Live news is scraped, streamed over Kafka, archived in a partitioned data lake, summarized by an LLM, and served through a React dashboard.

**Stack:** Java 21 · Spring Boot 3 · Apache Kafka · React + Zustand · DuckDB / AWS Athena · AWS S3 · AWS Bedrock (Claude)

![NetaNews dashboard](docs/dashboard.png)

```
┌──────────────┐    ┌─────────┐    ┌────────────────────┐    ┌───────────────┐
│   scraper    │───▶│  Kafka  │───▶│     processor      │───▶│    Storage    │
│ Spring Boot  │    │ (KRaft, │    │ Spring Kafka batch │    │ local FS / S3 │
│ @Scheduled   │    │ Docker) │    │ listener + LLM     │    └───────┬───────┘
│ News RSS     │    └─────────┘    │ trend summarizer   │            │
└──────────────┘                   └────────────────────┘            ▼
                                                              ┌───────────────┐
┌──────────────┐     REST (summaries + SQL analytics)         │   Analytics   │
│  dashboard   │◀─────────────────────────────────────────────│ DuckDB/Athena │
│ Spring Boot +│                                              └───────────────┘
│ React+Zustand│
└──────────────┘
```

## How it works

1. **scraper** — every 15 minutes, fetches Google News RSS for each politician in `politicians.yaml`, dedupes by URL (persisted seen-set), and publishes new articles as JSON to the `raw-articles` Kafka topic (keyed by politician for per-partition ordering).
2. **processor** — a Spring Kafka **batch listener** archives articles as Hive-partitioned JSONL (`raw/politician=<slug>/dt=<date>/articles.jsonl`); a scheduled **trend summarizer** collects the last 48h of headlines per politician and asks Claude for structured JSON (top 3 issues + sentiment + one-liner). An input-hash check makes re-runs free — no article changes, no LLM call.
3. **dashboard** — Spring Boot REST API + React/Zustand SPA (bundled into the same jar). Mention trends and source rankings come from SQL over the raw archive; the trending-issues card comes from the latest LLM summary.

## Profiles: laptop first, AWS with a flag

Every environment-specific concern sits behind a small interface, selected by Spring profile — the pipeline code is identical in both:

| Interface | `local` (default) | `aws` (`--spring.profiles.active=aws`) |
|---|---|---|
| `Storage` | Filesystem (`data/`) | **S3** (same key layout) |
| `Analytics` | **DuckDB** over local JSONL | **Athena** over S3 (`sql/athena_setup.sql`) |
| `LlmClient` | Claude Code CLI (`claude -p`) | **Bedrock** — Claude Haiku via the Anthropic Java SDK |

DuckDB and Athena are both SQL-over-files, so the queries mirror each other 1:1; the local `data/` directory and the S3 bucket share the same partition layout.

## Run it locally

Prereqs: JDK 21, Maven, Docker, Node 20+, [Claude Code](https://claude.com/claude-code) CLI (for local LLM summaries).

```bash
make demo        # Kafka + build + scraper + processor + dashboard
open http://localhost:8080
make stop        # tear down services (make kafka-down for Kafka)
```

Or piece by piece: `make kafka-up`, `make build`, then `make scraper` / `make processor` / `make dashboard` in separate terminals. Frontend dev loop: `cd dashboard-ui && npm run dev` (Vite on :5173, proxying `/api` to :8080).

## Run it on AWS

1. Create a bucket and export `NETANEWS_BUCKET=<bucket>`, `AWS_REGION=<region>` (credentials via the usual chain).
2. Enable **Anthropic Claude model access** in the Bedrock console (one-time).
3. Create the Athena table: run `sql/athena_setup.sql` (adjust the bucket), then `MSCK REPAIR TABLE netanews.raw_articles` as new daily partitions land.
4. Start processor and dashboard with `--spring.profiles.active=aws`.

Cost for a demo workload: S3/Athena ≈ free at KB scale; Bedrock ≈ $0.003 per summary (Haiku, ~2K in / 300 out tokens). No always-on infrastructure.

## Design notes

- **Kafka decouples ingestion from processing** — the scraper never blocks on storage or the LLM; the processor's consumer group can be scaled horizontally, and articles are keyed by politician so per-politician ordering is preserved.
- **Idempotent by construction** — URL dedupe at the scraper, input-hash skip at the summarizer: restarting any service never duplicates data or spends LLM tokens redundantly.
- **The data lake layout is the contract** — Hive-style partitions mean the exact same files serve DuckDB locally and Athena in the cloud, and the summarizer reads the archive rather than holding fragile in-memory state.
- **LLM output is treated as untrusted input** — responses are fence-stripped, parsed, and schema-checked before anything is written.

## Repo layout

```
common/        Article model, Storage interface (LocalFS + S3 impls), slug util
scraper/       Spring Boot: RSS → Kafka producer
processor/     Spring Boot: Kafka batch consumer → archive + LLM summarizer
dashboard/     Spring Boot: REST API + bundled React SPA
dashboard-ui/  Vite + React + Zustand frontend (builds into dashboard/)
sql/           Athena DDL + example queries
politicians.yaml, docker-compose.yml, Makefile
```
