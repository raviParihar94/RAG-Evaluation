package com.beelive.rag_eval.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefusalsTests {

    @ParameterizedTest
    @ValueSource(strings = {
            "I do not have enough relevant source information to answer this question.",
            "I do not have enough reliable information in my sources to answer this question. The following...",
            "I don\u2019t have enough information to answer that.",
            "The context does not contain any information about salaries.",
            "I cannot answer this question based on the documents.",
            "I'm unable to determine the date from the provided context.",
            "The office address is not mentioned in the provided context.",
            "There is no information about this in the documents."})
    void recognisesRefusals(String answer) {
        assertTrue(Refusals.isRefusal(answer));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Employees receive 20 days of leave.",
            "Staff who cannot answer calls must set an away message.",
            "Contractors do not have paid leave.",
            "The fee is not included in the price.",
            " "})
    void acceptsAnswers(String answer) {
        assertFalse(Refusals.isRefusal(answer));
    }
}
