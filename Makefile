CONTAINER_ENGINE := $(shell which podman || which docker)
COMPOSE := $(CONTAINER_ENGINE) compose

ifneq ("$(wildcard .env)","")
	include .env
	export
endif

up: ## Start all containers with the available container engine.
	$(COMPOSE) up -d --force-recreate

down: ## Stop all containers.
	$(COMPOSE) down

recreate: down ## Rebuild and recreate all containers.
	$(COMPOSE) up --build --force-recreate -d

.PHONY: run
run: ## Run the project locally.
	mvn spring-boot:run

.PHONY: install
install: ## Install dependencies
	mvn clean install

.PHONY: test
test: ## Run the tests and check their coverage. They start their own database, so Docker must be running.
	mvn clean verify

.PHONY: up-database
up-database: ## Start database container.
	$(COMPOSE) up -d database redis --force-recreate

.PHONY: generate-secret-key
generate-secret-key:
	@openssl rand -hex 32

.PHONY: setup-env
setup-env: ## Create .env from .env.example and generate a SECRET_KEY.
	@if [ -f .env ]; then \
		echo ".env already exists. Remove it first if you want to regenerate."; \
		exit 1; \
	fi
	@cp .env.example .env
	@SECRET=$$(openssl rand -hex 32); \
	perl -i -pe "s/^SECRET_KEY=.*/SECRET_KEY=$$SECRET/" .env
	@echo ".env created with a generated SECRET_KEY."

.DEFAULT_GOAL := help
help:
	@grep -E '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) | sed 's/Makefile://g' | awk 'BEGIN {FS = ":.*?## "}; {printf "\033[36m%-30s\033[0m %s\n", $$1, $$2}'
