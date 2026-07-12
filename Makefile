# Neta-News — local development targets

.PHONY: kafka-up kafka-down build ui scraper processor dashboard demo stop

kafka-up:            ## Start single-node Kafka (Docker)
	docker compose up -d

kafka-down:          ## Stop Kafka
	docker compose down

ui:                  ## Build the React dashboard into the Spring static dir
	cd dashboard-ui && npm install && npm run build

build: ui            ## Build everything (UI + all service jars)
	mvn -q -DskipTests package

scraper:             ## Run the scraper (foreground)
	java -jar scraper/target/scraper-0.1.0-SNAPSHOT.jar

processor:           ## Run the processor: archive + LLM summaries (foreground)
	java -jar processor/target/processor-0.1.0-SNAPSHOT.jar

dashboard:           ## Run the dashboard on :8080 (foreground)
	java -jar dashboard/target/dashboard-0.1.0-SNAPSHOT.jar

demo: kafka-up build ## One command: Kafka + build + all three services (background)
	java -jar scraper/target/scraper-0.1.0-SNAPSHOT.jar   > /tmp/neta-scraper.log   2>&1 &
	java -jar processor/target/processor-0.1.0-SNAPSHOT.jar > /tmp/neta-processor.log 2>&1 &
	java -jar dashboard/target/dashboard-0.1.0-SNAPSHOT.jar > /tmp/neta-dashboard.log 2>&1 &
	@echo "Dashboard: http://localhost:8080  (logs in /tmp/neta-*.log)"

stop:                ## Stop all background services
	-pkill -f 'scraper-0.1.0-SNAPSHOT.jar'
	-pkill -f 'processor-0.1.0-SNAPSHOT.jar'
	-pkill -f 'dashboard-0.1.0-SNAPSHOT.jar'
