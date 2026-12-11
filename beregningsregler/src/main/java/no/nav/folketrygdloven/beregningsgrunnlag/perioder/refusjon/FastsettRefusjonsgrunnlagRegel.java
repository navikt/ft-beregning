package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel;
import no.nav.folketrygdloven.regelmodelloversetter.EksportRegel;
import no.nav.folketrygdloven.regelmodelloversetter.RegelJsonMapper;
import no.nav.folketrygdloven.regelmodelloversetter.RegelmodellOversetter;
import no.nav.fpsak.nare.Ruleset;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.Specification;

@RuleDocumentation(FastsettRefusjonsgrunnlagRegel.ID)
public class FastsettRefusjonsgrunnlagRegel implements EksportRegel<RefusjonsgrunnlagModell> {

    static final String ID = "FT_44";

    public RefusjonsgrunnlagResultat fastsett(RefusjonsgrunnlagModell input) {
        var inputJson = RegelJsonMapper.asJson(input);
        var prosesstruktur = new RefusjonsgrunnlagProsesstruktur(input, new ArrayList<>(), new ArrayList<>());
        var evaluation = getSpecification().evaluate(prosesstruktur);
        return new RefusjonsgrunnlagResultat(prosesstruktur.refusjonsandeler(), RegelmodellOversetter.getRegelResultat(evaluation, inputJson));
    }

    @Override
    public Evaluation evaluer(RefusjonsgrunnlagModell input) {
        return getSpecification().evaluate(new RefusjonsgrunnlagProsesstruktur(input, new ArrayList<>(), new ArrayList<>()));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Specification<RefusjonsgrunnlagProsesstruktur> getSpecification() {
        var rs = new Ruleset<RefusjonsgrunnlagProsesstruktur>();
        var minsteBeløp = rs.beregningsRegel(VurderMinsteRefusjonsbeløp.ID, VurderMinsteRefusjonsbeløp.BESKRIVELSE,
            new VurderMinsteRefusjonsbeløp(), new FastsettRefusjonsgrunnlag());
        var periodiser = rs.beregningsRegel(PeriodiserRefusjonskrav.ID, PeriodiserRefusjonskrav.BESKRIVELSE,
            new PeriodiserRefusjonskrav(), minsteBeløp);
        var gyldigePerioder = rs.beregningsRegel(FastsettGyldigeRefusjonsperioder.ID, FastsettGyldigeRefusjonsperioder.BESKRIVELSE,
            new FastsettGyldigeRefusjonsperioder(), periodiser);
        var startdato = rs.beregningsRegel(FastsettStartdatoForRefusjon.ID, FastsettStartdatoForRefusjon.BESKRIVELSE,
            new FastsettStartdatoForRefusjon(), gyldigePerioder);
        return rs.beregningsRegel(VurderRefusjonskrav.ID, VurderRefusjonskrav.BESKRIVELSE, new VurderRefusjonskrav(), startdato);
    }

    record RefusjonsgrunnlagProsesstruktur(RefusjonsgrunnlagModell input,
                                         List<Kravgrunnlag> kravgrunnlag,
                                         List<Refusjonsandel> refusjonsandeler) {
    }

    static final class Kravgrunnlag {
        final Refusjonskrav krav;
        List<Periode> ansattperioder = List.of();
        LocalDate startdato;
        List<Periode> gyldigePerioder = List.of();
        List<Kravperioder> kravperioder = List.of();

        Kravgrunnlag(Refusjonskrav krav) {
            this.krav = krav;
        }
    }
}
