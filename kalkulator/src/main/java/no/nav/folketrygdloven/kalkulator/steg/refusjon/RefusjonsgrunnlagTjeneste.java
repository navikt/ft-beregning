package no.nav.folketrygdloven.kalkulator.steg.refusjon;

import static no.nav.folketrygdloven.kalkulator.adapter.regelmodelltilvl.MapRegelSporingFraRegelTilVL.mapRegelSporingGrunnlag;

import java.util.List;
import java.util.Optional;

import no.nav.folketrygdloven.kalkulator.adapter.regelmodelltilvl.MapRefusjonsgrunnlagFraRegelTilVL;
import no.nav.folketrygdloven.kalkulator.adapter.vltilregelmodell.periodisering.refusjon.MapRefusjonsgrunnlagFraVLTilRegel;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.output.RegelSporingAggregat;
import no.nav.folketrygdloven.kalkulus.kodeverk.BeregningsgrunnlagRegelType;
import no.nav.folketrygdloven.regelmodelloversetter.KalkulusRegler;

public class RefusjonsgrunnlagTjeneste {

    public RefusjonsgrunnlagResultat fastsettRefusjonsgrunnlag(BeregningsgrunnlagInput input) {
        var vurdering = opprettFordelingGrunnlag(input);
        if (vurdering.isEmpty()) {
            return new RefusjonsgrunnlagResultat(input.getBeregningsgrunnlag(), new FordelingGrunnlag(List.of()),
                new RegelSporingAggregat(List.of()));
        }
        var refusjonsvurdering = vurdering.get();
        var beregningsgrunnlag = PeriodiserBeregningsgrunnlagForRefusjon.periodiser(input, refusjonsvurdering.fordelingGrunnlag());
        return new RefusjonsgrunnlagResultat(beregningsgrunnlag, refusjonsvurdering.fordelingGrunnlag(),
            refusjonsvurdering.regelsporinger());
    }

    public Optional<RefusjonsvurderingResultat> opprettFordelingGrunnlag(BeregningsgrunnlagInput input) {
        if (input.getFordelingGrunnlag().isPresent()) {
            throw new IllegalArgumentException("Fordelingsgrunnlag skal ikke være satt ved fastsetting av refusjonsgrunnlag.");
        }
        var refusjonsmodell = MapRefusjonsgrunnlagFraVLTilRegel.map(input);
        if (refusjonsmodell.isEmpty()) {
            return Optional.empty();
        }
        var resultat = KalkulusRegler.fastsettRefusjonsgrunnlag(refusjonsmodell.get());
        var fordelingGrunnlag = MapRefusjonsgrunnlagFraRegelTilVL.map(resultat);
        var sporing = new RegelSporingAggregat(mapRegelSporingGrunnlag(resultat.regelResultat(),
            BeregningsgrunnlagRegelType.PERIODISERING_REFUSJON));
        return Optional.of(new RefusjonsvurderingResultat(fordelingGrunnlag, sporing));
    }

    public record RefusjonsvurderingResultat(FordelingGrunnlag fordelingGrunnlag, RegelSporingAggregat regelsporinger) {
    }

    public record RefusjonsgrunnlagResultat(BeregningsgrunnlagDto beregningsgrunnlag,
                                           FordelingGrunnlag fordelingGrunnlag,
                                           RegelSporingAggregat regelsporinger) {
    }
}
