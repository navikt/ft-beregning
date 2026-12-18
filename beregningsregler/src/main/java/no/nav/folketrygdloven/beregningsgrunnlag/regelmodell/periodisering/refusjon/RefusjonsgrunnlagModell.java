package no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;

/**
 * Fakta fra inntektsmeldinger og tilknyttede aktiviteter før refusjonskrav er vurdert og periodisert.
 */
public record RefusjonsgrunnlagModell(List<Refusjonskrav> refusjonskravListe,
                                      LocalDate skjæringstidspunkt,
                                      Ytelsestype ytelsestype,
                                      List<Ytelse> ytelser,
                                      List<ForenkletInntektsmelding> alleInntektsmeldinger,
                                      List<Utbetalingsperiode> utbetalingsperioder,
                                      boolean harUtbetalingsgradGrunnlag) {
    public RefusjonsgrunnlagModell {
        refusjonskravListe = List.copyOf(refusjonskravListe);
        ytelser = List.copyOf(ytelser);
        utbetalingsperioder = List.copyOf(utbetalingsperioder);
    }

    public record Refusjonskrav(Arbeidsforholdsinformasjon arbeidsforholdsinformasjon,
                               String journalpostId,
                               BigDecimal refusjonPerMnd,
                               LocalDate refusjonOpphører,
                               LocalDate startdatoPermisjon,
                               List<Refusjonsendring> endringer,
                               List<Yrkesaktivitet> yrkesaktiviteter,
                               List<Utbetalingsperiode> utbetalingsperioder) {
        public Refusjonskrav {
            endringer = List.copyOf(endringer);
            yrkesaktiviteter = List.copyOf(yrkesaktiviteter);
            utbetalingsperioder = List.copyOf(utbetalingsperioder);
        }
    }

    public record Refusjonsendring(LocalDate fom, BigDecimal refusjonPerMnd) {}

    public record Yrkesaktivitet(List<Periode> ansettelsesperioder,
                                List<Permisjon> permisjoner,
                                List<Utbetalingsperiode> utbetalingsperioder) {
        public Yrkesaktivitet {
            ansettelsesperioder = List.copyOf(ansettelsesperioder);
            permisjoner = List.copyOf(permisjoner);
            utbetalingsperioder = List.copyOf(utbetalingsperioder);
        }
    }

    public record Permisjon(Periode periode, BigDecimal prosentsats, Permisjonstype type) {}

    public record ForenkletInntektsmelding(Arbeidsgiver arbeidsgiver, LocalDate startdatoPermisjon, BigDecimal refusjonPrMnd, LocalDate mottattDato,
                                           String journalpostId, List<Refusjonsendring> endringer) {}

    public record Ytelse(Periode periode, Ytelsestype type) {}

    public record Utbetalingsperiode(Periode periode, BigDecimal utbetalingsgrad, BigDecimal aktivitetsgrad) {}

    public record Kravperioder(Periode periode, BigDecimal refusjonPerMnd){}

    public record Arbeidsforholdsinformasjon(Arbeidsgiver arbeidsgiver, String arbeidsforholdId) {}

    public enum Ytelsestype {
        FORELDREPENGER, SVANGERSKAPSPENGER, OMSORGSPENGER, PLEIEPENGER_SYKT_BARN,
        OPPLÆRINGSPENGER, PLEIEPENGER_NÆRSTÅENDE, ANNEN
    }

    public enum Permisjonstype {
        PERMISJON_MED_FORELDREPENGER, VELFERDSPERMISJON, ANNEN_PERMISJON_LOVFESTET, ANNEN
    }
}
