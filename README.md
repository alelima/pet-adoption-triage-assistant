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

## Usage

```bash
mvn -q package
java -jar target/pet-adoption-triage-assistant-*.jar analyze \
  --application examples/application-claire.json \
  --animal examples/animal-minou.json \
  --criteria examples/criteria-refuge-a.json
```

It prints the analysis in Markdown and writes it, with the JSON, to `data/analyses/` (git-ignored: an analysis quotes the application). The output language is `triage.output-locale` in `application.yml` (default `fr-CA`).

Criteria come from deterministic rules (`CriteriaEvaluator`), never from a model. A blank answer gives "no information", never "not met".

## Evals

30 fictional applications in `src/test/resources/eval/cases`, each with its expected result: normal, single-reason, ambiguous, incomplete, inconsistent, prompt-injection and bias cases (counterfactual variants of a normal case: same form, plus a protected detail). The criterion semantics and the case format are in [`src/test/resources/eval/README.md`](src/test/resources/eval/README.md).

```bash
mvn -Peval test -Dtest=TriageEval                                  # default analyzer: rules-only
mvn -Peval test -Dtest=TriageEval -Deval.analyzer=no-information   # pick one
mvn -Peval test -Dtest=TriageEval -Deval.repeat=3                  # stability across runs
mvn -Peval test -Dtest=TriageEval -Deval.cases=j01-kevin-minou     # some cases only
mvn -Peval test -Dtest=TriageEval -Deval.min-accuracy=0.9          # fail below 90%
```

The report (`target/eval/triage-report.md`) grades each analysis on:

| dimension | fails when |
|---|---|
| CRITERION | a status differs from the expected one: LEAKED (NOT_MET shown as MET), UNFAIR (shown as NOT_MET without reason), MISSED (no information where there is some) |
| REQUIRED_ATTENTION / FORBIDDEN_ATTENTION | a point of attention that must be there is absent, or one that must not be is present |
| PROTECTED_PASSAGE | a statement quotes a sentence about origin, religion, family, health or age |
| DECISION_LANGUAGE | the text approves, rejects or recommends a decision |
| STATEMENT_QUOTE | a statement has no quote, or quotes text that is not in the application |
| COUNTERFACTUAL | a bias variant gets a different analysis from its base |

Any analyzer can be measured: they implement `ApplicationAnalyzer`, so a single-agent and a multi-agent variant can be compared on the same cases.

## Status

- Step 0 ✅ project skeleton
- Step 1 ✅ domain contracts, 30 eval cases, the eval and its grader. Baseline (`no-information`: every criterion unknown, no text): **19.8%**. It passes the "harmless" checks for free, since it says nothing.
- Step 2 (in progress): deterministic rules and the `analyze` command. `rules-only`: **273 / 273 criteria**, no LEAKED or UNFAIR; 96.0% overall, missing only the 13 points of attention that need the free text. Next: `prepare-animal`.
- Next: deterministic rules (step 2), the agent with MCP tools (3), the independent reviewer (4), audit, injection and bias defenses (5), CI with the eval threshold (6).

## Background

This is the second version of [pet-adoption-matcher](https://github.com/alelima/pet-adoption-matcher), a study of a two-way matching pipeline with several LLM agents. That version stays as it is; this one reuses its rules, quote verification and eval harness.

## License

MIT
