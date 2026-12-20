Evaluate whether the retrieved context is relevant and sufficient for answering the input with the expected output.

Input:
{input}

Expected output:
{expectedOutput}

Retrieved context:
{context}

Return only valid JSON with this exact shape:
\{"score": <number between 0.0 and 1.0>, "reason": "brief explanation"\}

The score must be a number between 0.0 and 1.0. Score higher when the context directly supports the expected output and lower when it is irrelevant or incomplete.
