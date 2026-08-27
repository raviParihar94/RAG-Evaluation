**`SKILLS.md`**

# Evaluator Specifications & Threshold Limits

## 1. Faithfulness Evaluator
- **Metric Key**: `Faithfulness`
- **Goal**: Verifies zero ungrounded facts or hallucinations exist in output.
- **Default Threshold**: `>= 0.70`

## 2. Contextual Precision Evaluator
- **Metric Key**: `ContextualPrecision`
- **Goal**: Verifies top-ranked chunks carry high context density.
- **Default Threshold**: `>= 0.70`

## 3. Answer Relevancy Evaluator
- **Metric Key**: `AnswerRelevancy`
- **Goal**: Validates answer directness relative to input query.
- **Default Threshold**: `>= 0.80`