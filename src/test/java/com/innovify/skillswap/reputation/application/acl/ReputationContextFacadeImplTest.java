package com.innovify.skillswap.reputation.application.acl;

import static org.assertj.core.api.Assertions.assertThat;

import com.innovify.skillswap.reputation.application.fakes.FakeVerifierProfileContextFacade;
import com.innovify.skillswap.reputation.application.fakes.FakeVerifierReliabilityRepository;
import com.innovify.skillswap.reputation.domain.model.aggregates.VerifierReliability;
import com.innovify.skillswap.reputation.domain.services.DefaultVerifierReliabilityCalculator;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReputationContextFacadeImplTest {

    private final FakeVerifierReliabilityRepository reliabilities = new FakeVerifierReliabilityRepository();
    private final FakeVerifierProfileContextFacade profiles = new FakeVerifierProfileContextFacade();
    private final ReputationContextFacadeImpl facade = new ReputationContextFacadeImpl(reliabilities, profiles,
            new DefaultVerifierReliabilityCalculator());

    private void store(int userId, int resolved, int overturned) {
        var calculator = new DefaultVerifierReliabilityCalculator();
        VerifierReliability reliability = new VerifierReliability(userId);
        for (int i = 0; i < resolved; i++) {
            reliability.recordResolution(calculator);
        }
        for (int i = 0; i < overturned; i++) {
            reliability.recordOverturn(calculator);
        }
        reliabilities.save(reliability);
    }

    @Test
    void seniors_areTheGoldVerifiersWithAReliabilityOf90() {
        store(2, 100, 0);
        store(3, 99, 0);
        store(4, 120, 1);
        store(5, 150, 0);

        assertThat(facade.isSeniorVerifier(2)).isTrue();
        assertThat(facade.isSeniorVerifier(3)).isFalse();
        assertThat(facade.isSeniorVerifier(4)).isFalse();
        assertThat(facade.isSeniorVerifier(9)).isFalse();
        assertThat(facade.findSeniorVerifiers(List.of(2, 3, 4, 9))).containsExactly(2);
        assertThat(facade.findSeniorVerifiers(List.of())).isEmpty();
    }

    @Test
    void seniors_includeTheFoundersWithAReliabilityOf90WhateverTheirRank() {
        store(6, 0, 0);
        store(7, 10, 2);
        store(8, 10, 0);
        profiles.addFounder(6);
        profiles.addFounder(7);

        assertThat(facade.isSeniorVerifier(6)).isTrue();
        assertThat(facade.reliabilityOf(7).getAsInt()).isLessThan(90);
        assertThat(facade.isSeniorVerifier(7)).isFalse();
        assertThat(facade.isSeniorVerifier(8)).isFalse();
        assertThat(facade.findSeniorVerifiers(List.of(6, 7, 8))).containsExactly(6);
    }

    @Test
    void reliabilityOf_isTheScoreOfTheVerifierOrEmptyWithoutRecord() {
        store(2, 100, 0);
        store(3, 10, 5);

        assertThat(facade.reliabilityOf(2)).hasValue(100);
        assertThat(facade.reliabilityOf(3)).isPresent();
        assertThat(facade.reliabilityOf(3).getAsInt()).isLessThan(100);
        assertThat(facade.reliabilityOf(9)).isEmpty();
    }

    @Test
    void applySanction_takes25PointsAndSyncsTheRating() {
        store(2, 1, 0);

        facade.applySanction(2);

        VerifierReliability reliability = reliabilities.findByVerifierUserId(2).orElseThrow();
        assertThat(reliability.getSanctionsCount()).isEqualTo(1);
        assertThat(reliability.getScore().value()).isEqualTo(75);
        assertThat(profiles.updates()).containsExactly(new FakeVerifierProfileContextFacade.Update(2, 75));
    }

    @Test
    void applySanction_ofAVerifierWithoutRecord_startsTheirReliabilityWithTheSanction() {
        facade.applySanction(3);

        VerifierReliability reliability = reliabilities.findByVerifierUserId(3).orElseThrow();
        assertThat(reliability.getSanctionsCount()).isEqualTo(1);
        assertThat(reliability.getScore().value()).isEqualTo(75);
    }
}
