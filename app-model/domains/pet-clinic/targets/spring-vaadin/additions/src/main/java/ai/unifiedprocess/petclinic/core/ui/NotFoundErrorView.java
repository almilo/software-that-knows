package ai.unifiedprocess.petclinic.core.ui;

import ai.unifiedprocess.petclinic.welcome.ui.ViewWelcomePageView;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.ErrorParameter;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.ParentLayout;
import com.vaadin.flow.router.RouterLink;
import jakarta.servlet.http.HttpServletResponse;

// Written by hand. The page for an address without a row belongs to UC-010, which is in a later release;
// the starter does not have it, and the tests of this release open it. Its message comes from the model.
@ParentLayout(MainLayout.class)
public class NotFoundErrorView extends VerticalLayout implements HasErrorParameter<NotFoundException> {

	@Override
	public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<NotFoundException> parameter) {
		// Any other address: the menu of the starter also has the pages of later releases.
		var message = parameter.getException() instanceof RowNotFoundException notFound ? notFound.getMessage() : "This page does not exist in this release.";
		// Vaadin can show the same page again for the next address.
		removeAll();
		add(PageParts.heading("Something happened..."), new Paragraph(message), new RouterLink("Back to Home", ViewWelcomePageView.class));
		return HttpServletResponse.SC_NOT_FOUND;
	}

}
