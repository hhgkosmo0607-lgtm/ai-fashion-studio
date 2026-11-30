package com.aifashion.messenger.application;

import java.util.List;

import com.aifashion.TestcontainersConfiguration;
import com.aifashion.jobs.api.AttemptRecord;
import com.aifashion.jobs.application.JobWorker;
import com.aifashion.messenger.application.port.TopicPool;
import com.aifashion.messenger.application.port.TopicPool.Lane;
import com.aifashion.messenger.application.port.TopicSuggester;
import com.aifashion.platform.money.Money;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import static org.assertj.core.api.Assertions.assertThat;

/** The request becomes a job, and its answer lands in the pool: with a stand-in for the AI, never the real one. */
@SpringBootTest(properties = "app.scheduling.enabled=false")
@Import({ TestcontainersConfiguration.class, TopicSuggestionFlowIntegrationTest.FakeAi.class })
class TopicSuggestionFlowIntegrationTest {

	@Autowired TopicSuggestions suggestions;
	@Autowired TopicPool pool;
	@Autowired JobWorker worker;

	@Test
	void suggestedTopicsThatAreNewGoIntoThePool() {
		String known = pool.topics().getFirst().topic();
		FakeAi.answer = List.of(new TopicSuggester.Suggestion(Lane.HISTORY, "브르통 줄무늬 셔츠가 선원복이던 시절"),
				new TopicSuggester.Suggestion(Lane.CURIOSITY, known));
		int before = pool.topics().size();

		suggestions.request();
		suggestions.request();
		assertThat(suggestions.state().running()).isTrue();
		for (int i = 0; i < 10; i++) worker.runOnce();

		assertThat(suggestions.state()).isEqualTo(new TopicSuggestions.State(false, null));
		assertThat(FakeAi.calls).isEqualTo(1);
		assertThat(FakeAi.known).contains(known);
		assertThat(pool.topics()).hasSize(before + 1).extracting(TopicPool.Topic::topic).contains("브르통 줄무늬 셔츠가 선원복이던 시절");
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FakeAi {

		static volatile List<TopicSuggester.Suggestion> answer = List.of();
		static volatile List<String> known = List.of();
		static volatile int calls;

		@Bean
		@Primary
		TopicSuggester suggester() {
			return (knownTopics, perLane) -> {
				calls++;
				known = knownTopics;
				return new TopicSuggester.Result(answer, new AttemptRecord("fake", "fake", AttemptRecord.Operation.CHAT, null,
						null, 1, 1, 1, Money.ZERO, AttemptRecord.CostSource.SUBSCRIPTION, 1));
			};
		}

	}

}
