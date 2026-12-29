package com.stagepost.server.instance;

import java.util.List;

import com.stagepost.engine.move.OfferedAction;

/**
 * An instance together with what one caller can do with it now.
 *
 * <p>Created: 2026-12-29
 *
 * @param actions the workflow's actions; empty if someone else must act
 * @param editableFields fields the caller can change while acting
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceForCaller(OpenedInstance opened, List<OfferedAction> actions, List<String> editableFields,
		boolean canCancel, boolean canRetry, boolean canClose) {

	/** No acknowledgement came, so nobody knows whether the team saved the record. */
	public static final String NO_ACK = "NO_ACK";

}
