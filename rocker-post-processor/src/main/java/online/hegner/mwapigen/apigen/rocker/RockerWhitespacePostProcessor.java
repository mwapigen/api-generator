package online.hegner.mwapigen.apigen.rocker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fizzed.rocker.compiler.RockerConfiguration;
import com.fizzed.rocker.compiler.TemplateParser;
import com.fizzed.rocker.model.PlainText;
import com.fizzed.rocker.model.PostProcessorException;
import com.fizzed.rocker.model.TemplateModel;
import com.fizzed.rocker.model.TemplateModelPostProcessor;
import com.fizzed.rocker.model.TemplateUnit;
import com.fizzed.rocker.model.ValueExpression;

/**
 * Ported from bots-parent's {@code io.github.pfwikis.bots.utils.RockerPostProcessor}.
 *
 * <p>Collapses the whitespace the generator templates carry (they are written
 * with the shape of the emitted Java source in mind, so every newline and
 * indent would otherwise land in the rendered output):
 * <ul>
 * <li>leading tabs per line are dropped, newlines removed, runs of spaces
 * collapsed to one;</li>
 * <li>{@code @\n} value expressions become a single newline;</li>
 * <li>empty plain-text units are removed and adjacent plain-text units
 * re-combined.</li>
 * </ul>
 *
 * <p>Unlike bots-parent's version there is no package guard: all of this
 * generator's code templates want the whitespace collapsing. The one
 * exception is {@code GenReadme} (Task 9), which renders markdown whose
 * line structure must survive, so it is skipped by name.
 */
public class RockerWhitespacePostProcessor implements TemplateModelPostProcessor {

	final static Logger log = LoggerFactory.getLogger(RockerWhitespacePostProcessor.class);

	@Override
	public TemplateModel process(TemplateModel templateModel, int ppIndex) throws PostProcessorException {
		if ("GenReadme".equals(templateModel.getName()))
			return templateModel;
		templateModel.getUnits().replaceAll(this::handle);
		templateModel.getUnits().removeIf(tu -> tu instanceof PlainText pt && pt.getText().isEmpty());
		new TemplateParser(new RockerConfiguration()).combineAdjacentPlain(templateModel);

		return templateModel;
	}

	private TemplateUnit handle(TemplateUnit tu) {
		if (tu instanceof PlainText pt) {
			var txt = pt.getText();
			txt = txt.replaceAll("(?m)^\t+", "")
				.replace("\n", "")
				.replaceAll("  +", " ");
			return new PlainText(pt.getSourceRef(), txt);
		}
		if (tu instanceof ValueExpression ve) {
			if (ve.getExpression().equals("\\n") || ve.getExpression().equals("(\\n)")) {
				return new PlainText(ve.getSourceRef(), "\n");
			}
		}
		return tu;
	}
}
