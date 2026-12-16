package controllers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import javafx.fxml.FXML;
import javafx.scene.Cursor;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Window;
import models.Cuenta;
import models.Movimiento;
import models.Usuario;
import service.auth.SesionActual;
import service.resumen.PresupuestoService;
import service.resumen.PresupuestoService.Estado;
import service.resumen.PresupuestoService.FilaPresupuesto;
import service.exportar.OpcionesExportacion;
import service.resumen.ResumenService;
import service.resumen.ResumenService.FilaCuenta;
import service.resumen.ResumenService.FilaMovimiento;
import service.resumen.ResumenService.Resumen;
import util.Formato;

/**
 * Controlador de Resumen.fxml. Es una sola pantalla para la vista general (todas las cuentas) y para
 * cada cuenta: se le dice qué mostrar con mostrarTodas() o mostrarCuenta(cuenta) y el resto (tarjetas,
 * movimientos, filtros, mes y exportación) funciona igual. Los datos los calcula ResumenService.
 *
 * @author Fco Padilla + Claude
 */
public class ResumenController {

    // Trazos de los iconos que se crean en código (cuadrícula de 24x24)
    private static final String ICONO_BANCO = "M3 21 H21 M5 21 V11 M9 21 V11 M15 21 V11 M19 21 V11 M12 3 L3 9 H21 Z";
    private static final String ICONO_EFECTIVO = "M4 7 H19 A1 1 0 0 1 20 8 V19 A1 1 0 0 1 19 20 H5 A2 2 0 0 1 3 18 V6 A2 2 0 0 1 5 4 H17 M16 14 L16.01 14";
    private static final String ICONO_INGRESO = "M17 7 L7 17 M17 17 H7 V7";
    private static final String ICONO_GASTO = "M7 17 L17 7 M7 7 H17 V17";
    private static final String ICONO_SIGUIENTE = "M9 6 L15 12 L9 18";
    // 24 de la cuadrícula del icono escalados a 16 píxeles
    private static final double ESCALA_ICONO = 0.67;
    // Padding horizontal de .tarjeta-cuenta (16 a cada lado), para que el contenido ocupe todo el botón
    private static final double PADDING_TARJETA = 32;
    // Máximo de filas que se pintan a la vez en la tabla (el buscador permite llegar a las demás)
    private static final int MAX_FILAS = 50;
    // Ancho de cada columna de la tabla en %: fecha, concepto, categoría, cuenta, importe
    private static final double[] ANCHOS = { 10, 38, 18, 18, 16 };

    @FXML private ScrollPane raiz;
    @FXML private Button btnAnadirMovimiento;
    @FXML private Label lblEtiqueta;
    @FXML private Label lblTitulo;
    @FXML private Label lblSubtitulo;
    @FXML private MenuButton menuMes;
    @FXML private Label lblSaldoTitulo;
    @FXML private Label lblSaldoTotal;
    @FXML private Label lblSaldoDetalle;
    @FXML private Label lblIngresos;
    @FXML private Label lblIngresosDetalle;
    @FXML private Label lblGastos;
    @FXML private Label lblGastosDetalle;
    @FXML private VBox tarjetaBalance;
    @FXML private HBox avisoPresupuestos;
    @FXML private Label lblAvisoPresupuestos;
    @FXML private Label lblBalance;
    @FXML private Label lblBalanceDetalle;
    @FXML private GridPane gridCuentas;
    @FXML private Label lblNumMovimientos;
    @FXML private TextField txtBuscar;
    @FXML private MenuButton menuTipo;
    @FXML private VBox listaMovimientos;
    @FXML private Label lblVacio;
    @FXML private Label lblMas;

    private final ResumenService servicio = new ResumenService();
    private final PresupuestoService presupuestos = new PresupuestoService();
    private Consumer<Cuenta> alElegirCuenta = c -> { };
    private Runnable alCambiar = () -> { };
    // Se ejecuta al pulsar el aviso de presupuestos; recibe el mes que se está viendo
    private Consumer<YearMonth> alIrAPresupuestos = m -> { };
    // Cuenta que se muestra, o null para la vista general
    private Cuenta cuenta;
    private YearMonth mes = YearMonth.now();
    private Resumen datos;
    // Filtro de tipo de la tabla: null (todos), "ingreso" o "gasto"
    private String tipoFiltro;
    private String moneda = "EUR";
    // Máximo de presupuestos que se nombran en el aviso de la cabecera
    private static final int MAX_NOMBRES_AVISO = 3;
    // Explica el aviso al pasar el ratón (se instala una vez y solo cambia su texto)
    private final Tooltip explicacionAviso = new Tooltip();

    /**
     * Hace que la tabla se actualice al escribir en el buscador
     */
    @FXML
    private void initialize() {
        Tooltip.install(avisoPresupuestos, explicacionAviso);
        avisoPresupuestos.setCursor(Cursor.HAND);
        avisoPresupuestos.setOnMouseClicked(e -> alIrAPresupuestos.accept(mes));
        txtBuscar.textProperty().addListener((obs, antes, ahora) -> pintarMovimientos());
    }

    /**
     * Qué hacer cuando se pulsa la tarjeta de una cuenta
     * @param accion: recibe la cuenta elegida
     */
    public void setAlElegirCuenta(Consumer<Cuenta> accion) {
        this.alElegirCuenta = accion;
    }

    /**
     * Qué hacer cuando se añade un movimiento, para que se actualice lo que se ve fuera de esta pantalla
     * (los saldos de la barra lateral). Lo llama quien carga esta pantalla.
     * @param accion: refresco de la barra lateral
     */
    public void setAlCambiar(Runnable accion) {
        this.alCambiar = accion;
    }

    /**
     * Qué hacer cuando se pulsa el aviso de presupuestos de la cabecera: ir a Presupuestos, en el mes que se está viendo
     * @param accion: recibe el mes
     */
    public void setAlIrAPresupuestos(Consumer<YearMonth> accion) {
        this.alIrAPresupuestos = accion;
    }

    /**
     * Muestra la vista general: la suma de todas las cuentas
     */
    public void mostrarTodas() {
        this.cuenta = null;
        refrescar();
    }

    /**
     * Muestra el resumen de una sola cuenta, con el mismo formato que la vista general
     * @param cuenta: cuenta a mostrar
     */
    public void mostrarCuenta(Cuenta cuenta) {
        this.cuenta = cuenta;
        refrescar();
    }

    /**
     * Añade movimientos a la cuenta que se está viendo. Primero se pregunta si se quiere añadir uno a mano o
     * importar un archivo y después se abre el formulario o el importador. Al terminar, se muestra el mes del
     * movimiento (o del más reciente de los importados) y se actualizan los saldos.
     */
    @FXML
    private void anadirMovimiento() {
        Usuario usuario = SesionActual.getUsuario();
        if (cuenta == null || usuario == null) {
            return;
        }
        Window ventana = raiz.getScene().getWindow();
        switch (ElegirMovimientoController.preguntar(ventana)) {
            case MANUAL -> {
                Optional<Movimiento> guardado = MovimientoController.mostrar(ventana, usuario, cuenta);
                if (guardado.isPresent()) {
                    mes = YearMonth.from(LocalDate.parse(guardado.get().getFecha()));
                    refrescar();
                    alCambiar.run();
                }
            }
            case IMPORTAR -> {
                // Se muestra el mes del movimiento más reciente de los importados
                Optional<YearMonth> ultimoMes = ImportarMovimientosController.mostrar(ventana, usuario, cuenta);
                if (ultimoMes.isPresent()) {
                    mes = ultimoMes.get();
                    refrescar();
                    alCambiar.run();
                }
            }
            default -> { }
        }
    }

    /**
     * Abre la lista para editar o eliminar los movimientos del mes que se está viendo (y desactivar los recurrentes).
     * Si se cambia algo, se vuelve a pintar la pantalla y se actualizan los saldos de la barra lateral.
     */
    @FXML
    private void editarMovimientos() {
        Usuario usuario = SesionActual.getUsuario();
        if (usuario == null) {
            return;
        }
        if (EditarMovimientosController.mostrar(raiz.getScene().getWindow(), usuario, cuenta, mes)) {
            refrescar();
            alCambiar.run();
        }
    }

    /**
     * Muestra todos los tipos de movimiento
     */
    @FXML
    private void verTodos() {
        filtrarTipo(null, "Todos los tipos");
    }

    /**
     * Muestra solo los ingresos
     */
    @FXML
    private void verIngresos() {
        filtrarTipo("ingreso", "Ingresos");
    }

    /**
     * Muestra solo los gastos
     */
    @FXML
    private void verGastos() {
        filtrarTipo("gasto", "Gastos");
    }

    /**
     * Abre el diálogo de exportar con lo que se está viendo (la cuenta o todas, y el mes) y solo el resumen
     * activado; en el diálogo se puede cambiar todo y activar también las gráficas y los movimientos.
     */
    @FXML
    private void exportar() {
        Usuario usuario = SesionActual.getUsuario();
        if (usuario == null) {
            return;
        }
        ExportarController.mostrar(raiz.getScene().getWindow(), usuario,
                OpcionesExportacion.inicial(cuenta, false, mes, mes.getYear(), true, false));
    }

    /**
     * Vuelve a calcular los datos del mes y pinta toda la pantalla
     */
    private void refrescar() {
        Usuario usuario = SesionActual.getUsuario();
        if (usuario == null) {
            return;
        }
        moneda = usuario.getMoneda();
        datos = servicio.calcular(usuario, cuenta, mes);
        pintarCabecera(usuario);
        pintarAvisoPresupuestos(usuario);
        // El botón de añadir movimiento solo tiene sentido en una cuenta (un movimiento va en una cuenta)
        btnAnadirMovimiento.setVisible(cuenta != null);
        btnAnadirMovimiento.setManaged(cuenta != null);
        pintarMeses();
        pintarTarjetas();
        pintarCuentas();
        pintarMovimientos();
    }

    /**
     * Pone el título según se muestre la vista general o una cuenta
     * @param usuario: usuario que ha entrado
     */
    private void pintarCabecera(Usuario usuario) {
        String nombrePila = usuario.getNombre().trim().split("\\s+")[0];
        String nombreMes = Formato.nombreMes(mes);
        if (cuenta == null) {
            lblEtiqueta.setText("VISTA GENERAL");
            lblTitulo.setText("Todo tu dinero, en un solo lugar.");
            lblSubtitulo.setText("Hola, " + nombrePila + ". Este es el pulso de tus finanzas en " + nombreMes + ".");
        } else {
            lblEtiqueta.setText("efectivo".equals(cuenta.getTipo()) ? "EFECTIVO" : "CUENTA BANCARIA");
            lblTitulo.setText(cuenta.getNombre());
            lblSubtitulo.setText("Hola, " + nombrePila + ". Así se ha movido esta cuenta en " + nombreMes + ".");
        }
    }

    /**
     * Enseña, solo en la vista general, un aviso con los presupuestos del mes que están cerca del límite o superados
     * ("Comprueba el presupuesto Vivienda" o "Comprueba los presupuestos A, B y C"). Si todos van bien, no se ve.
     * @param usuario: usuario que ha entrado
     */
    private void pintarAvisoPresupuestos(Usuario usuario) {
        List<String> nombres = new ArrayList<>();
        boolean superado = false;
        if (cuenta == null) {
            for (FilaPresupuesto fila : presupuestos.calcular(usuario, mes).filas()) {
                if (fila.estado() == Estado.DENTRO) {
                    continue;
                }
                String nombre = fila.presupuesto().getNombre();
                nombres.add(nombre == null || nombre.isBlank() ? fila.nombreCategoria() : nombre);
                superado |= fila.estado() == Estado.SUPERADO;
            }
        }
        boolean hay = !nombres.isEmpty();
        avisoPresupuestos.setVisible(hay);
        avisoPresupuestos.setManaged(hay);
        if (!hay) {
            return;
        }
        // Con muchos, se nombran los tres primeros para que el aviso quepa junto a los filtros
        String texto;
        if (nombres.size() == 1) {
            texto = "Comprueba el presupuesto " + nombres.get(0);
        } else if (nombres.size() <= MAX_NOMBRES_AVISO) {
            texto = "Comprueba los presupuestos " + Formato.lista(nombres);
        } else {
            texto = "Comprueba los presupuestos " + String.join(", ", nombres.subList(0, MAX_NOMBRES_AVISO)) + " y "
                    + (nombres.size() - MAX_NOMBRES_AVISO) + " más";
        }
        lblAvisoPresupuestos.setText(texto);
        explicacionAviso.setText((superado ? "Hay presupuestos superados o cerca del límite en " + Formato.nombreMes(mes)
                : "Hay presupuestos cerca del límite en " + Formato.nombreMes(mes)) + ". Pulsa para verlos.");
    }

    /**
     * Rellena el selector de mes con los meses que tienen movimientos (más el actual)
     */
    private void pintarMeses() {
        menuMes.setText(Formato.mesConAnio(mes));
        menuMes.getItems().clear();
        for (YearMonth m : datos.meses()) {
            MenuItem item = new MenuItem(Formato.mesConAnio(m));
            item.setOnAction(e -> {
                mes = m;
                refrescar();
            });
            menuMes.getItems().add(item);
        }
    }

    /**
     * Rellena las cuatro tarjetas de arriba: saldo, ingresos, gastos y balance
     */
    private void pintarTarjetas() {
        lblSaldoTitulo.setText(cuenta == null ? "Saldo total disponible" : "Saldo disponible");
        lblSaldoTotal.setText(Formato.moneda(datos.saldoTotal(), moneda));
        lblSaldoDetalle.setText(detalleSaldo());

        lblIngresos.setText(Formato.moneda(datos.ingresos(), moneda));
        lblIngresosDetalle.setText(datos.numIngresos() == 0 ? "Sin ingresos registrados"
                : contar(datos.numIngresos(), "ingreso registrado", "ingresos registrados"));

        lblGastos.setText(Formato.moneda(datos.gastos(), moneda));
        lblGastosDetalle.setText(datos.numGastos() == 0 ? "Sin gastos registrados"
                : contar(datos.numGastos(), "gasto registrado", "gastos registrados"));

        lblBalance.setText(Formato.monedaConSigno(datos.balance(), moneda));
        // La tarjeta se tiñe de -resumen-balanceok si el balance es positivo y de -resumen-balancemal si es negativo (con 0 se queda blanca)
        tarjetaBalance.getStyleClass().removeAll("kpi-balance-ok", "kpi-balance-mal");
        if (datos.balance().signum() > 0) {
            tarjetaBalance.getStyleClass().add("kpi-balance-ok");
        } else if (datos.balance().signum() < 0) {
            tarjetaBalance.getStyleClass().add("kpi-balance-mal");
        }
        BigDecimal conservado = datos.porcentajeConservado();
        if (conservado != null) {
            lblBalanceDetalle.setText("Has conservado el " + Formato.porcentaje(conservado) + " de tus ingresos");
        } else if (datos.balance().signum() < 0) {
            lblBalanceDetalle.setText("Has gastado más de lo que has ingresado");
        } else {
            lblBalanceDetalle.setText("Aún no hay ingresos este mes");
        }
    }

    /**
     * @return Devuelve la frase bajo el saldo: en qué cuentas está repartido
     */
    private String detalleSaldo() {
        if (cuenta != null) {
            return "efectivo".equals(cuenta.getTipo()) ? "En tu cartera" : "En tu cuenta bancaria";
        }
        int bancos = datos.numBancos();
        int efectivo = datos.numEfectivo();
        if (bancos == 0 && efectivo == 0) {
            return "Aún no tienes cuentas";
        }
        String partes = bancos == 0 ? "" : contar(bancos, "banco", "bancos");
        if (efectivo > 0) {
            partes = bancos == 0 ? "efectivo" : partes + " y efectivo";
        }
        return "En " + partes;
    }

    /**
     * Pinta una tarjeta por cuenta (solo en la vista general; en la vista de una cuenta se oculta la fila)
     */
    private void pintarCuentas() {
        gridCuentas.getChildren().clear();
        boolean visible = cuenta == null;
        gridCuentas.setVisible(visible);
        gridCuentas.setManaged(visible);
        if (!visible) {
            return;
        }
        if (datos.cuentas().isEmpty()) {
            Label aviso = new Label("Aún no tienes cuentas. Añade la primera con \"Añadir cuenta\" en la barra lateral.");
            aviso.getStyleClass().add("texto-suave");
            aviso.setWrapText(true);
            gridCuentas.add(aviso, 0, 0, 3, 1);
            return;
        }
        int i = 0;
        for (FilaCuenta fila : datos.cuentas()) {
            gridCuentas.add(crearTarjetaCuenta(fila), i % 3, i / 3);
            i++;
        }
    }

    /**
     * Crea la tarjeta de una cuenta: icono, nombre, tipo y saldo. Al pulsarla se abre la cuenta.
     * @param fila: cuenta con su saldo
     * @return Devuelve el botón de la tarjeta
     */
    private Button crearTarjetaCuenta(FilaCuenta fila) {
        Cuenta c = fila.cuenta();
        boolean efectivo = "efectivo".equals(c.getTipo());

        Label nombre = new Label(c.getNombre());
        nombre.getStyleClass().add("tarjeta-cuenta-nombre");
        Label tipo = new Label(efectivo ? "Tu cartera" : "Cuenta bancaria");
        tipo.getStyleClass().add("tarjeta-cuenta-tipo");
        VBox textos = new VBox(2, nombre, tipo);
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(textos, Priority.ALWAYS);

        Label saldo = new Label(Formato.moneda(fila.saldo(), c.getMoneda()));
        saldo.getStyleClass().add("tarjeta-cuenta-saldo");
        saldo.setMinWidth(Region.USE_PREF_SIZE);

        HBox contenido = new HBox(12, cajaIcono(efectivo ? ICONO_EFECTIVO : ICONO_BANCO), textos, saldo, icono(ICONO_SIGUIENTE));
        contenido.setAlignment(Pos.CENTER_LEFT);

        Button tarjeta = new Button();
        tarjeta.setGraphic(contenido);
        tarjeta.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        tarjeta.getStyleClass().add("tarjeta-cuenta");
        tarjeta.setMaxWidth(Double.MAX_VALUE);
        contenido.prefWidthProperty().bind(tarjeta.widthProperty().subtract(PADDING_TARJETA));
        tarjeta.setOnAction(e -> alElegirCuenta.accept(c));
        return tarjeta;
    }

    /**
     * Cambia el filtro de tipo de la tabla
     * @param tipo: null (todos), "ingreso" o "gasto"
     * @param texto: lo que pone el botón del filtro
     */
    private void filtrarTipo(String tipo, String texto) {
        tipoFiltro = tipo;
        menuTipo.setText(texto);
        pintarMovimientos();
    }

    /**
     * Pinta la tabla de movimientos con el filtro de tipo y el texto del buscador (que mira el concepto,
     * la categoría y la cuenta). Solo se pintan los primeros MAX_FILAS.
     */
    private void pintarMovimientos() {
        if (datos == null) {
            return;
        }
        listaMovimientos.getChildren().clear();
        String busqueda = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim().toLowerCase(Locale.ROOT);
        List<FilaMovimiento> filas = datos.movimientos().stream()
                .filter(f -> tipoFiltro == null || tipoFiltro.equals(f.movimiento().getTipo()))
                .filter(f -> busqueda.isEmpty() || f.concepto().toLowerCase(Locale.ROOT).contains(busqueda)
                        || f.categoria().toLowerCase(Locale.ROOT).contains(busqueda)
                        || f.cuenta().toLowerCase(Locale.ROOT).contains(busqueda))
                .toList();

        lblNumMovimientos.setText(contar(filas.size(), "movimiento", "movimientos"));
        boolean vacia = filas.isEmpty();
        lblVacio.setVisible(vacia);
        lblVacio.setManaged(vacia);
        if (vacia) {
            lblVacio.setText(datos.movimientos().isEmpty() ? "No hay movimientos en " + Formato.nombreMes(mes) + "."
                    : "Ningún movimiento coincide con lo que buscas.");
        } else {
            listaMovimientos.getChildren().add(crearCabeceraTabla());
            for (FilaMovimiento fila : filas.subList(0, Math.min(MAX_FILAS, filas.size()))) {
                listaMovimientos.getChildren().add(crearFilaMovimiento(fila));
            }
        }
        boolean hayMas = filas.size() > MAX_FILAS;
        lblMas.setVisible(hayMas);
        lblMas.setManaged(hayMas);
        lblMas.setText("Se muestran los " + MAX_FILAS + " movimientos más recientes de " + filas.size()
                + ". Usa el buscador o el filtro para encontrar otros.");
    }

    /**
     * @return Devuelve la fila de títulos de la tabla (FECHA, CONCEPTO...)
     */
    private GridPane crearCabeceraTabla() {
        GridPane fila = nuevaFilaTabla("tabla-cabecera");
        String[] titulos = { "FECHA", "CONCEPTO", "CATEGORÍA", "CUENTA", "IMPORTE" };
        for (int i = 0; i < titulos.length; i++) {
            Label titulo = new Label(titulos[i]);
            titulo.getStyleClass().add("tabla-titulo");
            if (i == titulos.length - 1) {
                GridPane.setHalignment(titulo, HPos.RIGHT);
            }
            fila.add(titulo, i, 0);
        }
        return fila;
    }

    /**
     * Crea la fila de un movimiento: fecha, concepto con su icono, categoría, cuenta e importe con signo
     * @param fila: movimiento con los nombres de su categoría y su cuenta
     * @return Devuelve la fila
     */
    private GridPane crearFilaMovimiento(FilaMovimiento fila) {
        GridPane grid = nuevaFilaTabla("tabla-fila");

        Label fecha = celda(Formato.fechaCorta(fila.movimiento().getFecha()), "tabla-fecha");
        Label concepto = celda(fila.concepto(), "tabla-concepto");
        HBox conceptoConIcono = new HBox(10, cajaIcono(fila.esIngreso() ? ICONO_INGRESO : ICONO_GASTO), concepto);
        conceptoConIcono.setAlignment(Pos.CENTER_LEFT);

        BigDecimal importe = fila.esIngreso() ? fila.movimiento().getImporte() : fila.movimiento().getImporte().negate();
        Label valor = celda(Formato.monedaConSigno(importe, moneda), fila.esIngreso() ? "importe-ingreso" : "importe-gasto");
        GridPane.setHalignment(valor, HPos.RIGHT);

        grid.add(fecha, 0, 0);
        grid.add(conceptoConIcono, 1, 0);
        grid.add(celda(fila.categoria(), "tabla-texto"), 2, 0);
        grid.add(celda(fila.cuenta(), "tabla-texto"), 3, 0);
        grid.add(valor, 4, 0);
        return grid;
    }

    /**
     * Crea una fila vacía de la tabla con los anchos de columna de ANCHOS (los mismos para la cabecera y las filas)
     * @param clase: clase CSS de la fila
     * @return Devuelve la fila
     */
    private GridPane nuevaFilaTabla(String clase) {
        GridPane fila = new GridPane();
        fila.getStyleClass().add(clase);
        for (double ancho : ANCHOS) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(ancho);
            columna.setHgrow(Priority.ALWAYS);
            fila.getColumnConstraints().add(columna);
        }
        // Todo centrado en vertical, para que el icono y el texto de una fila queden alineados
        RowConstraints centrada = new RowConstraints();
        centrada.setValignment(VPos.CENTER);
        fila.getRowConstraints().add(centrada);
        return fila;
    }

    /**
     * Crea una celda de texto que se corta con puntos suspensivos si no cabe
     * @param texto: contenido
     * @param clase: clase CSS
     * @return Devuelve la etiqueta
     */
    private Label celda(String texto, String clase) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(clase);
        etiqueta.setMaxWidth(Double.MAX_VALUE);
        return etiqueta;
    }

    /**
     * Icono dentro de un cuadrado redondeado de color suave, como en las tarjetas y las filas
     * @param trazo: trazo SVG del icono
     * @return Devuelve el cuadrado con el icono
     */
    private StackPane cajaIcono(String trazo) {
        StackPane caja = new StackPane(icono(trazo));
        caja.getStyleClass().add("icono-caja");
        return caja;
    }

    /**
     * Crea un icono de 16 píxeles
     * @param contenido: trazo SVG
     * @return Devuelve el icono
     */
    private Group icono(String contenido) {
        SVGPath trazo = new SVGPath();
        trazo.setContent(contenido);
        trazo.getStyleClass().add("icono");
        trazo.setScaleX(ESCALA_ICONO);
        trazo.setScaleY(ESCALA_ICONO);
        return new Group(trazo);
    }

    /**
     * Escribe una cantidad con su palabra en singular o plural
     * @param n: cantidad
     * @param singular: palabra si es 1
     * @param plural: palabra si no es 1
     * @return Devuelve el texto, por ejemplo "1 gasto" o "10 gastos"
     */
    private String contar(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }
}
