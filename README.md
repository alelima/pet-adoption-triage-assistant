# pet-adoption-triage-assistant

Assisted screening of pet adoption applications for animal shelters. A study project.

The system **never approves or rejects** an application. It prepares an analysis for the shelter's team:

- a summary of the application;
- the shelter's criteria: met, not met, or no information;
- points of attention and questions to ask in the interview;
- for every statement, the quote from the application that supports it.

## Design

- **Deterministic rules** for objective requirements (housing, yard, other animals, children, hours alone, the animal's profile). Plain, tested code; no LLM.
- **One LLM agent**, only for free text (motivation letter, interview notes), with **read-only MCP tools**.
- An **independent reviewer** that sees only the final analysis and the original application, and flags every statement without support.
- The model is reached through an **OpenAI-compatible API** (Ollama or vLLM, locally). Model and URL are configuration.
- **Privacy, prompt injection and bias** are requirements, with tests. Synthetic data only.
- **Evals come first**: 20 to 30 fictional applications with expected results, run by one command, with a threshold in CI.

## Status

Step 0: project skeleton. See the plan in the first pull requests.

## Background

This is the second version of [pet-adoption-matcher](https://github.com/alelima/pet-adoption-matcher), a study of a two-way matching pipeline with several LLM agents. That version stays as it is; this one reuses its rules, quote verification and eval harness.

## License

MIT
