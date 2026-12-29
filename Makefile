.PHONY: help install dev backend frontend test test-mysql build docker-up docker-h2 docker-down clean

help: ## List targets
	@grep -E '^[a-z0-9-]+:.*##' $(MAKEFILE_LIST) | sed 's/:.*## /\t/' | expand -t 16

install: ## Install frontend dependencies
	cd frontend && npm ci

dev: ## Run backend (H2 + demo data) and frontend together
	$(MAKE) -j2 backend frontend

backend: ## Run the backend on :8080 with in-memory H2 and demo data
	cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

frontend: ## Run the Vite dev server on :5173
	cd frontend && npm run dev

test: ## Run the backend test suite on H2
	cd backend && ./mvnw test

test-mysql: ## Run the suite on MySQL; needs TEST_DB_URL, TEST_DB_USER, TEST_DB_PASSWORD (wipes that database)
	@test -n "$$TEST_DB_URL" || { echo "Set TEST_DB_URL to a throwaway MySQL database"; exit 1; }
	cd backend && ./mvnw test

build: ## Build the backend jar and the frontend bundle
	cd backend && ./mvnw package -DskipTests
	cd frontend && npm ci && npm run build

docker-up: ## Build and run everything with MySQL 8 on http://localhost:3000
	docker compose up --build

docker-h2: ## Build and run without MySQL
	SPRING_PROFILES_ACTIVE=dev docker compose up --build --no-deps backend frontend

docker-down: ## Stop the containers and keep the data
	docker compose down

clean: ## Remove build output
	rm -rf backend/target frontend/dist
