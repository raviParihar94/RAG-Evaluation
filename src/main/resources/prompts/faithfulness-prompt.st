Evaluate whether the answer is supported by the provided context.

Context:
{context}

Answer:
{actualOutput}

Return only valid JSON with this exact shape:
\{"score": <number between 0.0 and 1.0>, "reason": "brief explanation"\}

The score must be a number between 0.0 and 1.0. Score 1.0 when every material claim is supported by the context, and score 0.0 when the answer contradicts or ignores the context.
