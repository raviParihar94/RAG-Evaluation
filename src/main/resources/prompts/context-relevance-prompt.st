Evaluate whether the retrieved context is relevant and useful for answering the user's query.

User Query:
{input}

Retrieved Context:
{context}

Return only valid JSON with this exact shape:
\{"score": <number between 0.0 and 1.0>, "reason": "brief explanation"\}

The score must be a number between 0.0 and 1.0:
- 1.0: Context is highly relevant and contains information needed to answer the query
- 0.75-0.99: Context is mostly relevant with some useful information
- 0.5-0.74: Context is partially relevant but missing key information
- 0.25-0.49: Context is only tangentially related to the query
- 0.0-0.24: Context is irrelevant to the query

Consider: Does the context contain information that helps answer the query? Are there key concepts from the query present in the context?
