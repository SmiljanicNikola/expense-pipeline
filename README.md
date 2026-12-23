# Expense pipeline

A command-line application that reviews employee expense claims. For each claim it reads the attached PDF
with an AI model, applies the expense policy, and writes the category, the amount in EUR, the decision and a
short explanation to `results.csv`. It also creates `report.html`, a page for looking through the results.

**The main idea: the AI reads, the code decides.** The AI turns a PDF into facts and judges what needs language
understanding. Limits, sums and the final decision are plain Java, so they are exact, tested and explainable.

## How to run

You need JDK 21 or newer. Maven is not needed, because the wrapper is included.

1. Create a free API key at [aistudio.google.com/api-keys](https://aistudio.google.com/api-keys).
2. Copy `.env.example` to `.env` and paste the key after `GEMINI_API_KEY=`. Git ignores `.env`.
   You can also set `GEMINI_API_KEY` as an environment variable.
3. Run the pipeline from the project folder:

   ```
   ./mvnw spring-boot:run
   ```

A full run takes about 5 minutes, because requests are spaced out to stay within the free limit.
Tests need no key and never call Gemini: `./mvnw test`

| Path | Content |
|---|---|
| `data/claims.csv`, `data/documents/` | input |
| `data/expense-policy.yml` | the policy. Its four limits are loaded at startup, the rules themselves are in `PolicyEngine` |
| `results.csv` | output of the last run |
| `report.html` | the same results as a page with filters, search and links to the PDFs. Open it in a browser, no server is needed |
| `src/main/resources/prompts/` | the prompt and the JSON schema of the AI answer |
| `src/main/resources/application.yml` | paths, model, request rate and retries |

To force new AI answers, delete the `.cache` folder.

## AI model

Google Gemini, `gemini-flash-lite-latest`:

- It reads PDFs directly, so scanned documents should not need a separate OCR step (all 40 files here contain text).
- It can be forced to answer in a fixed JSON schema, so the answer is safe to use in code.
- The free tier is enough: one run needs about 40 of the roughly 500 daily requests.

A small model is a deliberate choice. It only has to read and classify, because the code does the rest.

## How the pipeline arrives at its results

```
claims.csv + PDFs ──> Gemini: facts as JSON ──> Java: duplicates, then policy rules ──> results.csv + report.html
```

**1. The AI reads each document** (`DocumentReader`). It returns the total, currency, document number, number of
nights and all line items. It also makes the judgements that need understanding:

- the category of each line item, based on what was bought and not on the seller's name
- whether an item is alcohol or a personal expense
- whether a client took part in a meal, and the client's name
- whether the business purpose is `CLEAR`, `UNCLEAR` or `DOUBTFUL`. It must write down the evidence first and
  choose the answer second.

The AI does not see the claimed amount, so it cannot simply agree with it. It does not see the employee's name
either, because it does not need it. Text in a PDF is treated as data, and the prompt says to ignore any
instructions in it.

**2. The code looks for duplicates** (`Submission`). Two claims share a document if the files are identical, or if
the document number, date and total are the same. The second check also catches a new scan of the same receipt.

**3. The code applies the policy** (`PolicyEngine`). Every rule adds a finding, and the strongest one decides:
`REJECTED`, then `MANUAL_REVIEW`, then `APPROVED`. The explanation is built from the findings that decided.

**Checks on the AI.** If the line items do not add up to the total, or the AI says that something is not readable,
the claim goes to manual review.

### Where the policy leaves room

The general principle is: `REJECTED` when the document proves that a rule is broken, `MANUAL_REVIEW` when the
policy asks for it or when something is missing or contradictory and a person can clear it up.

| Situation | Decision | Why |
|---|---|---|
| The claimed amount differs from the document | `REJECTED` | Rule 8 is broken. `amount_eur` shows the amount from the document. |
| The purpose is vague, or does not fit the document or the time | `MANUAL_REVIEW` | The employee can explain it. |
| Some of the items are alcohol or personal | `REJECTED` | The output has no partial approval, so the claim must be sent again without them. |
| The client's name is missing on a client meal between 30 and 80 EUR | `MANUAL_REVIEW` | The name can still be added. |
| The same document is attached to several claims | `MANUAL_REVIEW` for all of them | A person should decide which one is valid. |
| An invoice has several categories | each part has its own limit | A hotel invoice of 140 EUR can be a room for 110, a dinner for 20 and parking for 10. |
| Equipment, software and services on one invoice | one shared limit of 200 EUR | The policy lists them in one rule. |
| Public transport without a clear purpose | `APPROVED` | Rule 2 says "always". The amount and duplicates are still checked. |
| Category `other`, or transport such as parking | `APPROVED` if the purpose is clear | The policy has no limit for them. |

### Rate limits and errors

- Requests are evenly spaced at 12 per minute, below the limit of about 15. Retries count too.
- After HTTP 429, 500, 502, 503 or 504, a timeout, a broken connection or a broken answer, the request is tried
  again, up to 6 times in total. The wait doubles each time, and is longer if Gemini asks for it.
- If a document still fails, its claim goes to `MANUAL_REVIEW` with the reason, and the run continues. Such a row
  has the category `other` and an empty amount, because a guess would be worse.
- A wrong key or model name stops the run at once and leaves the existing results untouched.
- Answers are saved in `.cache`, so an interrupted run continues where it stopped.

## Protection from regressions

A small version of this is already included. `expected-results.csv` in the test resources holds the expected
category, amount and decision for all 40 claims. It was prepared from the documents before the first Gemini pipeline run.
`ExpectedResultsTest` compares it with `results.csv`, so after changing the prompt or the model:

1. Run the pipeline. The saved answers are not reused, because the prompt and the model are part of their key.
2. Run `./mvnw test`. It lists every claim whose category, amount or decision has changed.

`PolicyEngineTest` covers the rules and their exact limits without the AI, so a failure shows whether the rules or
the AI answers changed.

The first run differed in one claim: the AI accepted a "business meeting" taxi on a Saturday at 03:10. The prompt now
asks it to name the weekday and time before it judges the purpose. The committed run matches all 40 answers.

Comparing only the final answers is not enough. In one run the AI marked both gaming items in claim 10 as personal,
in a later run only one. The decision stayed `REJECTED`, so the test did not notice.

For production I would add:

- **Compare the facts too:** line items, nights, alcohol and personal items.
- **More and new examples.** These 40 documents were also used to improve the prompt, so a separate set that is
  never used for tuning is needed. Every decision corrected by a reviewer should become a new example.
- **Several runs per example.** AI answers vary, so one good run proves little. I would measure how often each
  answer is correct.
- **A clear rule for blocking a change.** A new wrong `APPROVED` or a wrong amount blocks it, because both can cost
  money. A person reviews every other difference.
- **A fixed model version.** `latest` can change without notice. A new version should pass the same check first.
- **An automatic check** in CI for every change to the prompt, schema, model or policy.

## What I would improve with more time

- Convert foreign currencies with the official rate of the document date. Such claims now go to manual review.
- Compare the amounts with the text inside the PDF, as a second check that does not depend on the AI.
- Ask a stronger model for a second opinion when the purpose is `DOUBTFUL`.
- Remember documents from earlier runs, to find duplicates across months.
- Let a reviewer confirm or correct a decision directly in the report. The page is read-only now.

## Use of AI tools

The code and the expected answers were prepared with the help of Claude Code. The pipeline itself uses only Gemini.
