You are a fact-checking expert. Analyze the answer and identify any claims that are NOT supported by or cannot be verified against the provided context.

Query:
{query}

Context:
{context}

Answer to verify:
{answer}

Return ONLY valid JSON with this exact shape (no markdown, no code blocks):
\{"score": <number between 0.0 and 1.0>, "ungroundedClaims": ["claim1", "claim2"], "reasoning": "brief explanation"\}

Score must be between 0.0 and 1.0:
- 1.0: Every claim in the answer is clearly supported by the context
- 0.8-0.9: Minor unsupported details but core claims are grounded
- 0.5-0.7: Multiple claims lack clear support from context
- 0.0-0.4: Answer contains significant fabrications not in context

For ungroundedClaims, list ONLY the specific claims that appear unsupported by context.
Be strict about proper nouns, numbers, specific facts, and named entities - these MUST appear in context.
