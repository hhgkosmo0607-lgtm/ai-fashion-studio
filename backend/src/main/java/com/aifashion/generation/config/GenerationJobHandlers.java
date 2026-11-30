package com.aifashion.generation.config;

import com.aifashion.generation.application.AssetReview;
import com.aifashion.generation.application.ImageGenerationJobs;
import com.aifashion.jobs.api.JobContext;
import com.aifashion.jobs.api.JobHandler;
import com.aifashion.jobs.api.JobOutcome;
import com.aifashion.jobs.api.JobType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the generation steps with the job worker. */
@Configuration(proxyBeanMethods = false)
class GenerationJobHandlers {

	@Bean
	JobHandler modelReferenceHandler(ImageGenerationJobs images, AssetReview review) {
		return handler(JobType.GENERATE_MODEL_REF, images::modelReference, review);
	}

	@Bean
	JobHandler lookHandler(ImageGenerationJobs images, AssetReview review) {
		return handler(JobType.GENERATE_OUTFIT_IMAGE, images::look, review);
	}

	@Bean
	JobHandler coverHandler(ImageGenerationJobs images, AssetReview review) {
		return handler(JobType.GENERATE_COVER, images::cover, review);
	}

	@Bean
	JobHandler evaluationHandler(AssetReview review) {
		return handler(JobType.EVALUATE_ASSET, review::evaluate, review);
	}

	private static JobHandler handler(JobType type, java.util.function.Function<JobContext, JobOutcome> body, AssetReview review) {
		return new JobHandler() {
			@Override
			public JobType type() {
				return type;
			}

			@Override
			public JobOutcome handle(JobContext context) {
				return body.apply(context);
			}

			@Override
			public void abandoned(JobContext context, String code) {
				review.jobEnded(context);
			}
		};
	}

}
