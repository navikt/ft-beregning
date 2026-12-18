package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.time.LocalDate;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

final class RefusjonskravProsesstruktur {

    private final Refusjonskrav krav;
    private List<Periode> ansattperioder = List.of();
    private LocalDate startdato;
    private List<Periode> gyldigePerioder = List.of();
    private List<Kravperioder> kravperioder = List.of();
    // TODO Vurder om vi skal ha eget kodeverk her eller bruke RefusjonUtfall
    private LocalDateTimeline<Utfall> vilkårsvurderinger;

    RefusjonskravProsesstruktur(Refusjonskrav krav) {
        this.krav = krav;
    }

    Refusjonskrav getKrav() {
        return krav;
    }

    List<Periode> getAnsattperioder() {
        return ansattperioder;
    }

    void setAnsattperioder(List<Periode> ansattperioder) {
        this.ansattperioder = List.copyOf(ansattperioder);
    }

    LocalDate getStartdato() {
        return startdato;
    }

    void setStartdato(LocalDate startdato) {
        this.startdato = startdato;
    }

    List<Periode> getGyldigePerioder() {
        return gyldigePerioder;
    }

    void setGyldigePerioder(List<Periode> gyldigePerioder) {
        this.gyldigePerioder = List.copyOf(gyldigePerioder);
    }

    List<Kravperioder> getKravperioder() {
        return kravperioder;
    }

    void setKravperioder(List<Kravperioder> kravperioder) {
        this.kravperioder = List.copyOf(kravperioder);
    }

    public LocalDateTimeline<Utfall> getVilkårsvurderinger() {
        return vilkårsvurderinger;
    }

    void setVilkårsvurderinger(LocalDateTimeline<Utfall> vilkårsvurderinger) {
        this.vilkårsvurderinger = vilkårsvurderinger;
    }
}
