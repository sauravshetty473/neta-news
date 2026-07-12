# Neta-News — Politician Trending Dashboard

A resume portfolio project demonstrating **Java 21, Spring Boot 3, Kafka, async processing, AWS S3, Athena, and Bedrock (LLM)** through a simple, end-to-end data pipeline: scrape news about politicians → stream over Kafka → store → summarize with an LLM → serve a dashboard where anyone can check what's trending for a politician.

---

## Architecture

```
┌──────────────┐    ┌─────────┐    ┌────────────────────┐    ┌──────────────┐
│   scraper    │───▶│  Kafka  │───▶│     processor      │───▶│   Storage    │
│ (Spring Boot │    │ (Docker)│    │  (Spring Kafka,    │    │ local FS / S3│
│  @Scheduled, │    └─────────┘    │  batches articles, │    └──────┬───────┘
│  News RSS)   │                   │  calls LLM)        │           │
└──────────────┘                   └────────────────────┘           ▼
                                                             ┌──────────────┐
┌──────────────┐                                             │  Analytics   │
│  dashboard   │◀───────── summaries + SQL queries ──────────│ DuckDB/Athena│
│ (Spring Web +│                                             └──────────────┘
│  simple UI)  │
└──────────────┘
```

## Profiles (local vs aws)

Everything runs on the laptop first; AWS is a config switch, not a rewrite.
**Spring profiles** (`--spring.profiles.active=local|aws`, default `local`)
select backend implementations behind three small interfaces:

| Interface | `local` profile | `aws` profile |
|---|---|---|
| `Storage` | Local filesystem (`data/` dir, same partition layout) | S3 |
| `Analytics` | DuckDB JDBC (SQL directly over the local JSONL) | Athena |
| `LlmClient` | `claude -p` headless via ProcessBuilder (Claude subscription, $0) | Bedrock (Claude Haiku 4.5, `anthropic-java` SDK + `BedrockMantleBackend`) |

Implementations are Spring beans annotated `@Profile("local")` / `@Profile("aws")`.
Kafka, the scraper, the consumer loop, and the dashboard are identical in both
profiles. DuckDB is a deliberate stand-in for Athena — both are SQL-over-files,
so the queries port almost verbatim.

## Components (Maven multi-module)

### `common`
- `Article` record (politician, title, source, url, publishedAt, scrapedAt),
  JSON (de)serialization, shared constants (topic names, partition layout).

### `scraper` (Spring Boot)
- `@Scheduled` job: for each politician in `politicians.yaml`, fetch
  **Google News RSS** (`https://news.google.com/rss/search?q=<name>`).
- Parse with **Rome** (`com.rometools:rome`), dedupe by URL (seen-set
  persisted to `data/seen-urls.txt`).
- Publish new articles as JSON to Kafka topic **`raw-articles`** via
  `KafkaTemplate`.

### `processor` (Spring Boot)
- `@KafkaListener` on `raw-articles`, two responsibilities:
  1. **Raw archival** — append articles as JSONL via the `Storage` interface,
     partitioned for Athena/DuckDB:
     `raw/politician=<name>/dt=2026-07-12/articles.jsonl`
  2. **Batch summarization** — buffer per politician (flush every N articles
     or T minutes), call `LlmClient` with:
     *"Given these headlines about <politician>, produce a JSON summary:
     top 3 trending issues, one-line description each, overall sentiment."*
     Write summary JSON to `summaries/politician=<name>/latest.json`.
- Demonstrates: consumer groups, batching, retries, structured LLM output.

### `dashboard` (Spring Boot Web)
- REST endpoints:
  - `GET /api/politicians` — list tracked politicians
  - `GET /api/politicians/{name}/summary` — latest LLM summary
  - `GET /api/politicians/{name}/stats` — mention counts via `Analytics`
- Static single-page UI (no framework): pick a politician → trending issues,
  sentiment, mention-count chart, recent headlines.

## AWS Footprint & Cost (aws profile only)

| Service | Usage | Est. cost |
|---|---|---|
| S3 | A few MB of JSON | ~free |
| Athena | $5/TB scanned; our data is KBs | ~free |
| Bedrock (Haiku 4.5) | ~2K in / 300 out tokens per summary | ~$0.003/summary |
| **Total for dev + demo** | | **well under $5** |

Local profile costs $0 (Kafka in Docker, filesystem, DuckDB, Claude subscription).

## Repo Layout

```
neta-news/
├── PLAN.md
├── README.md                 # resume-facing: architecture diagram, screenshots
├── docker-compose.yml        # Kafka (single-node KRaft)
├── pom.xml                   # parent POM
├── politicians.yaml
├── common/
├── scraper/
├── processor/
├── dashboard/
└── data/                     # local-profile storage (gitignored)
```

## Build Order (each step independently demoable)

1. ✅ **Kafka up** — docker-compose, verified produce/consume round-trip.
2. ✅ **Scraper → Kafka** — RSS, dedupe (persistent, restart-verified), publish.
3. ✅ **Processor → Storage (raw)** — batch listener, 798 articles → 211
   partition files.
4. ✅ **Analytics** — DuckDB over local JSONL, verified; Athena DDL in `sql/`.
5. ✅ **LLM summarizer** — `claude -p` (haiku) summaries, input-hash skip
   verified; Bedrock impl behind `@Profile("aws")`.
6. ✅ **Dashboard** — REST API + React/Zustand SPA bundled into the jar.
7. ✅ **Polish + AWS profile** — S3Storage, AthenaAnalytics, BedrockLlmClient
   (compile-verified; runtime pending AWS account setup), README, Makefile.

## Prerequisites

- Docker Desktop (Kafka) ✅
- JDK 21 + Maven 3.9 ✅
- Claude Code CLI (local LLM profile) ✅
- Later: AWS account + credentials (S3, Athena, Bedrock model access)

## Explicit Non-Goals (keep it simple)

- No real Twitter/X API (paid) — Google News RSS is the source.
- No MSK/EKS/Lambda — local Kafka + local Spring Boot services.
- No auth, no user accounts, no database beyond files/S3.
- No frontend framework.
