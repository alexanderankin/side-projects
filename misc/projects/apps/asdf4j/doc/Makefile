ADDR ?= 127.0.0.1:8000
MKDOCS = uv run --locked mkdocs

.PHONY: help init serve build check clean

help:
	@echo "make init   Sync the docs environment with uv"
	@echo "make serve  Preview with live reload at http://$(ADDR)"
	@echo "make build  Generate the static site in site/"
	@echo "make check  Build and fail on warnings"
	@echo "make clean  Remove the generated site"

init:
	uv sync --locked

serve:
	$(MKDOCS) serve --dev-addr $(ADDR)

build:
	$(MKDOCS) build

check:
	$(MKDOCS) build --strict

clean:
	rm -rf site
