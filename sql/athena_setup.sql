-- AWS-profile setup: Athena external table over the same layout the local
-- profile queries with DuckDB. Run once in the Athena console (adjust bucket).

CREATE DATABASE IF NOT EXISTS netanews;

CREATE EXTERNAL TABLE IF NOT EXISTS netanews.raw_articles (
  politician_name string,  -- display name inside the JSON ("politician" is the partition col)
  title        string,
  source       string,
  url          string,
  published_at string,
  scraped_at   string
)
PARTITIONED BY (politician string, dt string)
ROW FORMAT SERDE 'org.openx.data.jsonserde.JsonSerDe'
LOCATION 's3://YOUR_BUCKET/raw/'
TBLPROPERTIES ('ignore.malformed.json' = 'true');

-- Discover partitions after new data lands:
MSCK REPAIR TABLE netanews.raw_articles;

-- Example queries (mirror DuckDbAnalytics):

-- mentions per politician, last 7 days
SELECT politician, COUNT(*) AS mentions
FROM netanews.raw_articles
WHERE date(dt) >= current_date - interval '7' day
GROUP BY politician
ORDER BY mentions DESC;

-- per-day trend for one politician
SELECT dt, COUNT(*) AS mentions
FROM netanews.raw_articles
WHERE politician = 'narendra-modi'
  AND date(dt) >= current_date - interval '7' day
GROUP BY dt
ORDER BY dt;
