package com.stagepost.server.page;

import com.stagepost.server.definition.DefinitionService;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.stereotype.Component;

/**
 * Which links the top of each page shows. The pages behind them check the rights again.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component("navigation")
public class Navigation {

	private final DefinitionService definitions;

	private final CurrentCaller caller;

	Navigation(DefinitionService definitions, CurrentCaller caller) {
		this.definitions = definitions;
		this.caller = caller;
	}

	/** Whether to show the pages for admins and workflow owners. */
	public boolean showsManagement() {
		return definitions.mayManage(caller.get());
	}

}
