package com.stagepost.sdk.handler;

import java.util.Map;

import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.EndedEvent;
import com.stagepost.sdk.receive.OnDelivered;
import com.stagepost.sdk.receive.OnEnded;
import com.stagepost.sdk.receive.OnState;
import com.stagepost.sdk.receive.StateEvent;
import org.junit.jupiter.api.Test;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Finding the team's methods.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class HandlerRegistryTests {

	private static HandlerRegistry registry(Class<?>... beans) {
		AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
		context.register(beans);
		context.registerBean(HandlerRegistry.class);
		context.refresh();
		return context.getBean(HandlerRegistry.class);
	}

	@Test
	void findsMethodsWithTheirDataType() {
		HandlerRegistry registry = registry(Handlers.class);
		assertThat(registry.delivered("loan").dataType()).isEqualTo(Loan.class);
		assertThat(registry.delivered("raw").dataType()).isEqualTo(Object.class);
		assertThat(registry.delivered("map").dataType().getTypeName()).contains("Map<java.lang.String");
		assertThat(registry.state("loan")).hasSize(2);
		assertThat(registry.ended("loan")).hasSize(1);
		assertThat(registry.delivered("other")).isNull();
		assertThat(registry.state("other")).isEmpty();
	}

	@Test
	void callsMethodsThroughAProxy() throws Throwable {
		AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
		int[] calls = new int[1];
		context.registerBean(Handlers.class);
		context.registerBean(HandlerRegistry.class);
		context.getBeanFactory().addBeanPostProcessor(new org.springframework.beans.factory.config.BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String name) {
				if (!(bean instanceof Handlers)) {
					return bean;
				}
				ProxyFactory proxy = new ProxyFactory(bean);
				proxy.setProxyTargetClass(true);
				proxy.addAdvice((org.aopalliance.intercept.MethodInterceptor) call -> {
					calls[0]++;
					return call.proceed();
				});
				return proxy.getProxy();
			}
		});
		context.refresh();
		context.getBean(HandlerRegistry.class).ended("loan").getFirst().call(null);
		assertThat(calls[0]).isEqualTo(1);
	}

	@Test
	void refusesTwoMethodsForOneWorkflow() {
		assertThatIllegalStateException().isThrownBy(() -> registry(Handlers.class, SecondLoanHandler.class))
			.withMessageContaining("Only one @OnDelivered")
			.withMessageContaining("SecondLoanHandler.save");
	}

	@Test
	void refusesAWrongArgument() {
		assertThatIllegalStateException().isThrownBy(() -> registry(WrongArgument.class))
			.withMessageContaining("must take exactly one " + DeliveredRecord.class.getName());
	}

	record Loan(int amount) {
	}

	static class Handlers {

		@OnDelivered("loan")
		public void save(DeliveredRecord<Loan> loan) {
		}

		@OnDelivered("raw")
		@SuppressWarnings("rawtypes")
		void raw(DeliveredRecord loan) {
		}

		@OnDelivered("map")
		void map(DeliveredRecord<Map<String, Object>> loan) {
		}

		@OnState("loan")
		void state(StateEvent event) {
		}

		@OnState("loan")
		void stateToo(StateEvent event) {
		}

		@OnEnded("loan")
		public void ended(EndedEvent event) {
		}

	}

	static class SecondLoanHandler {

		@OnDelivered("loan")
		void save(DeliveredRecord<Loan> loan) {
		}

	}

	static class WrongArgument {

		@OnDelivered("loan")
		void save(Loan loan) {
		}

	}

}
