package com.stagepost.sdk.start;

/**
 * What to start: the workflow, the record and who starts it.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class WorkflowStart {

	private final String workflow;

	private String recordKey;

	private Object data;

	private String pageUrl;

	private Object previousData;

	private String baseVersion;

	private String starterId;

	private String idempotencyKey;

	private WorkflowStart(String workflow) {
		this.workflow = workflow;
	}

	public static WorkflowStart of(String workflow) {
		return new WorkflowStart(workflow);
	}

	/** What the record is about, such as a loan reference. Must be set. */
	public WorkflowStart recordKey(Object recordKey) {
		this.recordKey = asText(recordKey);
		return this;
	}

	/** The record: any object that Jackson writes as a JSON object. Must be set. */
	public WorkflowStart data(Object data) {
		this.data = data;
		return this;
	}

	/** Link to the team's own page for this record. */
	public WorkflowStart pageUrl(String pageUrl) {
		this.pageUrl = pageUrl;
		return this;
	}

	/** The existing record and its version, when the workflow changes something that already exists. */
	public WorkflowStart changing(Object previousData, Object baseVersion) {
		this.previousData = previousData;
		this.baseVersion = asText(baseVersion);
		return this;
	}

	/**
	 * The person who starts it, as the login provider knows them. Only needed where nobody is signed in;
	 * otherwise the ID comes from the current login.
	 */
	public WorkflowStart starterId(String starterId) {
		this.starterId = starterId;
		return this;
	}

	/**
	 * Only needed to repeat a start safely across several calls of {@link Workflows#start}, at most 100
	 * ASCII characters. Without it, every call gets a new key.
	 */
	public WorkflowStart idempotencyKey(String idempotencyKey) {
		this.idempotencyKey = idempotencyKey;
		return this;
	}

	String workflow() {
		return this.workflow;
	}

	String recordKey() {
		return this.recordKey;
	}

	Object data() {
		return this.data;
	}

	String pageUrl() {
		return this.pageUrl;
	}

	Object previousData() {
		return this.previousData;
	}

	String baseVersion() {
		return this.baseVersion;
	}

	String starterId() {
		return this.starterId;
	}

	String idempotencyKey() {
		return this.idempotencyKey;
	}

	private static String asText(Object value) {
		return (value != null) ? value.toString() : null;
	}

}
