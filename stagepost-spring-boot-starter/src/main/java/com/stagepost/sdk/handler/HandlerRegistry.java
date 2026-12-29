package com.stagepost.sdk.handler;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.EndedEvent;
import com.stagepost.sdk.receive.OnDelivered;
import com.stagepost.sdk.receive.OnEnded;
import com.stagepost.sdk.receive.OnState;
import com.stagepost.sdk.receive.StateEvent;

import org.springframework.aop.framework.autoproxy.AutoProxyUtils;
import org.springframework.aop.scope.ScopedProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * The team's annotated methods by workflow, found once at startup. A method that could never work stops
 * the application from starting.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class HandlerRegistry implements SmartInitializingSingleton {

	private final ConfigurableListableBeanFactory beans;

	private final MultiValueMap<String, TeamMethod> delivered = new LinkedMultiValueMap<>();

	private final MultiValueMap<String, TeamMethod> state = new LinkedMultiValueMap<>();

	private final MultiValueMap<String, TeamMethod> ended = new LinkedMultiValueMap<>();

	public HandlerRegistry(ConfigurableListableBeanFactory beans) {
		this.beans = beans;
	}

	/** The method that saves this workflow's records, or null. */
	public TeamMethod delivered(String workflow) {
		return this.delivered.getFirst(workflow);
	}

	public List<TeamMethod> state(String workflow) {
		return this.state.getOrDefault(workflow, List.of());
	}

	public List<TeamMethod> ended(String workflow) {
		return this.ended.getOrDefault(workflow, List.of());
	}

	@Override
	public void afterSingletonsInstantiated() {
		for (String name : this.beans.getBeanNamesForType(Object.class, true, false)) {
			Class<?> type = ScopedProxyUtils.isScopedTarget(name) ? null
					: AutoProxyUtils.determineTargetClass(this.beans, name);
			if (type != null && AnnotationUtils.isCandidateClass(type,
					List.of(OnDelivered.class, OnState.class, OnEnded.class))) {
				find(name, type, OnDelivered.class, OnDelivered::value, DeliveredRecord.class, this.delivered);
				find(name, type, OnState.class, OnState::value, StateEvent.class, this.state);
				find(name, type, OnEnded.class, OnEnded::value, EndedEvent.class, this.ended);
			}
		}
		this.delivered.forEach((workflow, methods) -> {
			if (methods.size() > 1) {
				throw new IllegalStateException(
						"Only one @OnDelivered method is allowed for workflow '" + workflow + "', found " + methods);
			}
		});
	}

	private <A extends Annotation> void find(String beanName, Class<?> type, Class<A> annotation,
			Function<A, String> workflow, Class<?> argument, MultiValueMap<String, TeamMethod> found) {
		Map<Method, A> methods = MethodIntrospector.selectMethods(type,
				(Method method) -> AnnotatedElementUtils.findMergedAnnotation(method, annotation));
		methods.forEach((method, marker) -> {
			if (method.getParameterCount() != 1 || method.getParameterTypes()[0] != argument) {
				throw new IllegalStateException("@" + annotation.getSimpleName() + " method " + type.getName() + "."
						+ method.getName() + " must take exactly one " + argument.getName());
			}
			Class<?> beanType = this.beans.getType(beanName);
			Method callable = AopUtils.selectInvocableMethod(method, (beanType != null) ? beanType : type);
			found.add(workflow.apply(marker),
					new TeamMethod(() -> this.beans.getBean(beanName), callable, dataType(method, type)));
		});
	}

	private static Type dataType(Method method, Class<?> type) {
		ResolvableType argument = ResolvableType.forMethodParameter(method, 0, type);
		if (argument.toClass() != DeliveredRecord.class) {
			return null;
		}
		ResolvableType data = argument.getGeneric(0);
		return (data.resolve() != null) ? data.getType() : Object.class;
	}

}
