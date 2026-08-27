# Spring AI RAG Evaluation Framework

Production-grade Spring Boot port of Python's `deepeval` framework using Spring AI Evaluator APIs.

## Features
- **RAG Execution Engine**: Vector search retrieval and dynamic LLM contextual response generation.
- **RAG Triad Metrics**: Faithfulness, Contextual Precision, and Answer Relevancy LLM-as-a-Judge evaluators.
- **Synthetic Dataset Generation**: Automatic generation of test cases from document context.
- **Batch Evaluation Pipeline**: Batch assertion testing with automated scoring reports.
- **JUnit 5 Integration**: Automated assertion testing for CI/CD environments.

## Quick Start
```bash
export SPRING_AI_OPENAI_API_KEY="your-api-key"
mvn spring-boot:run