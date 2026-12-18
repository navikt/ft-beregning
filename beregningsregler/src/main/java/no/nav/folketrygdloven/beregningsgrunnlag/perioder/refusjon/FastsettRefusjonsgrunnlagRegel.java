package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat;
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
        var prosesstruktur = new RefusjonsgrunnlagProsesstruktur(input);
        var evaluation = getSpecification().evaluate(prosesstruktur);
        return new RefusjonsgrunnlagResultat(prosesstruktur.getRefusjonsandeler(), RegelmodellOversetter.getRegelResultat(evaluation, inputJson));
    }

    @Override
    public Evaluation evaluer(RefusjonsgrunnlagModell input) {
        return getSpecification().evaluate(new RefusjonsgrunnlagProsesstruktur(input));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Specification<RefusjonsgrunnlagProsesstruktur> getSpecification() {
        var rs = new Ruleset<RefusjonsgrunnlagProsesstruktur>();
        var vurderRefusjonsfrist = rs.beregningsRegel(VurderRefusjonsfristVilkår.ID, VurderRefusjonsfristVilkår.BESKRIVELSE,
            new VurderRefusjonsfristVilkår(), new OpprettRefusjonsandeler());
        var minsteBeløp = rs.beregningsRegel(VurderMinsteRefusjonsbeløp.ID, VurderMinsteRefusjonsbeløp.BESKRIVELSE,
            new VurderMinsteRefusjonsbeløp(), vurderRefusjonsfrist);
        var periodiser = rs.beregningsRegel(PeriodiserRefusjonskrav.ID, PeriodiserRefusjonskrav.BESKRIVELSE,
            new PeriodiserRefusjonskrav(), minsteBeløp);
        var gyldigePerioder = rs.beregningsRegel(FastsettGyldigeRefusjonsperioder.ID, FastsettGyldigeRefusjonsperioder.BESKRIVELSE,
            new FastsettGyldigeRefusjonsperioder(), periodiser);
        var startdato = rs.beregningsRegel(FastsettStartdatoForRefusjon.ID, FastsettStartdatoForRefusjon.BESKRIVELSE,
            new FastsettStartdatoForRefusjon(), gyldigePerioder);
        return rs.beregningsRegel(VelgRelevanteRefusjonskrav.ID, VelgRelevanteRefusjonskrav.BESKRIVELSE, new VelgRelevanteRefusjonskrav(), startdato);
    }
}
