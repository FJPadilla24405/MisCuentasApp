package util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

/**
 * Formatos para mostrar datos en pantalla (importes con moneda e iniciales de un nombre).
 *
 * @author Fco Padilla + Claude
 */
public final class Formato {

    // Idioma con el que se escriben los importes: 1.750,00 €
    private static final Locale ES = Locale.forLanguageTag("es-ES");

    /**
     * Constructor base vacío
     */
    private Formato() {
    }

    /**
     * Da formato de moneda a un importe: separador de miles con punto, dos decimales con coma y el
     * símbolo de la moneda detrás (por ejemplo 5.750,00 €). Se usa un patrón fijo porque el formato
     * de moneda de Java para español no pone el punto en los miles de cuatro cifras.
     * @param valor: importe a mostrar
     * @param moneda: código de moneda de tres letras (EUR, USD...)
     * @return Devuelve el importe como texto
     */
    public static String moneda(BigDecimal valor, String moneda) {
        DecimalFormat formato = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(ES));
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return formato.format(valor) + "\u00A0" + simbolo(moneda);
    }

    /**
     * Símbolo de una moneda en español (EUR es €). Si el código no es válido se devuelve tal cual.
     * @param moneda: código de moneda de tres letras
     * @return Devuelve el símbolo
     */
    public static String simbolo(String moneda) {
        try {
            return Currency.getInstance(moneda).getSymbol(ES);
        } catch (IllegalArgumentException | NullPointerException e) {
            return moneda == null ? "" : moneda;
        }
    }

    /**
     * Iniciales de un nombre para el avatar: las de las dos primeras palabras ("Lucía Martín" es LM)
     * o las dos primeras letras si solo hay una palabra.
     * @param nombre: nombre completo
     * @return Devuelve las iniciales en mayúsculas, o "?" si el nombre está vacío
     */
    public static String iniciales(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "?";
        }
        String[] palabras = nombre.trim().split("\\s+");
        String iniciales;
        if (palabras.length >= 2) {
            iniciales = palabras[0].substring(0, 1) + palabras[1].substring(0, 1);
        } else {
            iniciales = palabras[0].substring(0, Math.min(2, palabras[0].length()));
        }
        return iniciales.toUpperCase(ES);
    }

    // Nombres de los meses en español y abreviaturas (septiembre se abrevia sept)
    private static final String[] MESES = { "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre" };
    private static final String[] MESES_CORTOS = { "ene", "feb", "mar", "abr", "may", "jun", "jul", "ago",
            "sept", "oct", "nov", "dic" };

    /**
     * Da formato de moneda a un importe poniéndole siempre el signo: +1.500,00 € o −200,00 €. El cero va sin signo.
     * @param valor: importe a mostrar
     * @param moneda: código de moneda de tres letras
     * @return Devuelve el importe con signo como texto
     */
    public static String monedaConSigno(BigDecimal valor, String moneda) {
        if (valor.signum() == 0) {
            return moneda(valor, moneda);
        }
        return (valor.signum() > 0 ? "+" : "\u2212") + moneda(valor.abs(), moneda);
    }

    /**
     * Da formato a un porcentaje con un decimal y coma: 48,4 %
     * @param porcentaje: valor entre 0 y 100
     * @return Devuelve el porcentaje como texto
     */
    public static String porcentaje(BigDecimal porcentaje) {
        DecimalFormat formato = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(ES));
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return formato.format(porcentaje) + "\u00A0%";
    }

    /**
     * Fecha corta para las tablas: de 2026-09-29 sale "29 sept".
     * @param iso: fecha en formato yyyy-MM-dd
     * @return Devuelve la fecha corta, o el texto tal cual si no es una fecha válida
     */
    public static String fechaCorta(String iso) {
        try {
            LocalDate fecha = LocalDate.parse(iso);
            return fecha.getDayOfMonth() + " " + MESES_CORTOS[fecha.getMonthValue() - 1];
        } catch (DateTimeParseException | NullPointerException e) {
            return iso == null ? "" : iso;
        }
    }

    /**
     * @param mes: mes y año
     * @return Devuelve el nombre del mes en minúscula: septiembre
     */
    public static String nombreMes(YearMonth mes) {
        return MESES[mes.getMonthValue() - 1];
    }

    /**
     * @param mes: mes y año
     * @return Devuelve la abreviatura del mes en minúscula: sept
     */
    public static String mesCorto(YearMonth mes) {
        return MESES_CORTOS[mes.getMonthValue() - 1];
    }

    /**
     * @param mes: número de mes (1 a 12)
     * @return Devuelve la abreviatura del mes con la primera letra en mayúscula: Ene, Feb... Sept
     */
    public static String mesCortoMayuscula(int mes) {
        String corto = MESES_CORTOS[mes - 1];
        return corto.substring(0, 1).toUpperCase(ES) + corto.substring(1);
    }

    /**
     * @param mes: mes y año
     * @return Devuelve el nombre del mes con la primera letra en mayúscula: Septiembre
     */
    public static String nombreMesMayuscula(YearMonth mes) {
        String nombre = nombreMes(mes);
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1);
    }

    /**
     * Importe con moneda sin los decimales cuando son cero: 3.000 € o 1.250,50 €. Sirve para los ejes de
     * las gráficas y para los textos en los que los céntimos estorban.
     * @param valor: importe a mostrar
     * @param moneda: código de moneda de tres letras
     * @return Devuelve el importe como texto
     */
    public static String monedaCorta(BigDecimal valor, String moneda) {
        BigDecimal redondeado = valor.setScale(2, RoundingMode.HALF_UP);
        if (redondeado.remainder(BigDecimal.ONE).signum() != 0) {
            return moneda(redondeado, moneda);
        }
        DecimalFormat formato = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES));
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return formato.format(redondeado) + "\u00A0" + simbolo(moneda);
    }

    /**
     * @param mes: mes y año
     * @return Devuelve el mes con su año y la primera letra en mayúscula: Septiembre 2026
     */
    public static String mesConAnio(YearMonth mes) {
        String nombre = nombreMes(mes);
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1) + " " + mes.getYear();
    }

    /**
     * Porcentaje sin el ",0" cuando es exacto: 90 % o 75,7 %
     * @param porcentaje: valor entre 0 y 100 o más
     * @return Devuelve el porcentaje como texto
     */
    public static String porcentajeCorto(BigDecimal porcentaje) {
        String texto = porcentaje(porcentaje);
        return texto.replace(",0\u00A0%", "\u00A0%");
    }

    /**
     * Une nombres en una frase: "A", "A y B" o "A, B y C"
     * @param nombres: nombres a unir
     * @return Devuelve el texto
     */
    public static String lista(List<String> nombres) {
        if (nombres.isEmpty()) {
            return "";
        }
        if (nombres.size() == 1) {
            return nombres.get(0);
        }
        return String.join(", ", nombres.subList(0, nombres.size() - 1)) + " y " + nombres.get(nombres.size() - 1);
    }
}
