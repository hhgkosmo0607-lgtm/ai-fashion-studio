package com.aifashion.export.domain;

/** Shares the sample deck with tests in other packages. */
public final class ExportDomainTestAccess {

	private ExportDomainTestAccess() {
	}

	public static SlideComposer.Deck deck() {
		return ExportDomainTest.deck();
	}

}
