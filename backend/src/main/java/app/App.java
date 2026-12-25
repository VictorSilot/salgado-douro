package app;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@SpringBootApplication
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class App {
  public record Producto(String nombre, double compra, double venta, int cantidad) {}
  public record Config(double precio, double costo, int dias, double meta, double cuotas,
      double cuotasFuturas, boolean usarFuturas, double otros, double limite,
      boolean automatico, int unidades, List<Producto> productos) {}

  private final JdbcTemplate db;
  private final ObjectMapper json;
  App(JdbcTemplate db, ObjectMapper json) { this.db = db; this.json = json; }
  public static void main(String[] args) { SpringApplication.run(App.class, args); }

  private static void exigir(boolean ok, String msg) {
    if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
  }

  private static void validar(Config c) {
    exigir(c.precio() >= 0 && c.costo() >= 0 && c.meta() >= 0 && c.cuotas() >= 0
        && c.cuotasFuturas() >= 0 && c.otros() >= 0 && c.unidades() >= 0, "No se permiten negativos");
    exigir(c.dias() >= 1 && c.dias() <= 31, "Días: entre 1 y 31");
    exigir(c.limite() > 0, "El límite debe ser mayor que cero");
    exigir(c.productos() != null && c.productos().stream()
        .allMatch(p -> p.compra() >= 0 && p.venta() >= 0 && p.cantidad() >= 0), "Producto inválido");
  }

  @GetMapping("/health")
  Map<String, String> health() { return Map.of("status", "ok"); }

  @GetMapping("/config")
  Config leer() throws Exception {
    var filas = db.queryForList("select datos from config where id=1", String.class);
    if (filas.isEmpty())
      return new Config(5, 2.5, 22, 6000, 1000, 3400, false, 0, 110000, true, 100, List.of());
    return json.readValue(filas.get(0), Config.class);
  }

  @PutMapping("/config")
  void guardar(@RequestBody Config c) throws Exception {
    validar(c);
    db.update("merge into config(id,datos) key(id) values(1,?)", json.writeValueAsString(c));
  }

  public record Venta(LocalDate fecha, int unidades) {}

  @PostMapping("/ventas")
  void vender(@RequestBody Venta v) {
    exigir(v.fecha() != null && v.unidades() >= 0, "Venta inválida");
    db.update("merge into venta(fecha,unidades) key(fecha) values(?,?)", v.fecha(), v.unidades());
  }

  @PostMapping("/analisis")
  Map<String, Object> analizar(@RequestBody Config c, @RequestParam String mes) {
    validar(c);
    double margen = c.precio() - c.costo();
    double extraFact = 0, extraCosto = 0;
    for (var p : c.productos()) {
      extraFact += p.venta() * p.cantidad() * c.dias();
      extraCosto += p.compra() * p.cantidad() * c.dias();
    }
    double compromisos = (c.usarFuturas() ? c.cuotasFuturas() : c.cuotas()) + c.otros();
    double falta = Math.max(0, c.meta() + compromisos - (extraFact - extraCosto));
    Integer necesarias = margen > 0 ? (int) Math.ceil(falta / (margen * c.dias()) - 1e-9) : null;
    int u = c.automatico() ? (necesarias == null ? 0 : necesarias) : c.unidades();
    double fact = u * c.precio() * c.dias(), costo = u * c.costo() * c.dias();
    double total = fact + extraFact;
    double disponible = total - costo - extraCosto - compromisos;
    double anual = total * 12;

    // Máximo de salgados/día sin superar el límite
    Integer maxUnidades = c.precio() > 0
        ? (int) Math.max(0, Math.floor((c.limite() / 12 - extraFact) / (c.precio() * c.dias()))) : null;
    Double maxGanancia = maxUnidades == null ? null
        : maxUnidades * margen * c.dias() + extraFact - extraCosto - compromisos;

    YearMonth ym;
    try { ym = YearMonth.parse(mes); }
    catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mes invalido, use AAAA-MM"); }
    var reales = db.query("select unidades from venta where fecha between ? and ? order by fecha",
        (r, i) -> r.getInt(1), ym.atDay(1), ym.atEndOfMonth());
    var realAcum = new ArrayList<Integer>();
    int suma = 0;
    for (int x : reales) realAcum.add(suma += x);

    var informe = new ArrayList<String>();
    if (margen <= 0) informe.add("Cada salgado no deja margen. Suba el precio o baje el costo antes de producir más.");
    else informe.add("Margen por salgado: R$ %.2f (%.0f%% del precio).".formatted(margen, margen / c.precio() * 100));
    informe.add(disponible >= c.meta()
        ? "Con %d salgados por día la simulación cumple la meta: quedan R$ %.2f al mes.".formatted(u, disponible)
        : "Con %d salgados por día faltan R$ %.2f al mes para la meta.".formatted(u, c.meta() - disponible));
    if (anual > c.limite()) informe.add(("La facturación anual supera el límite en R$ %.2f. Dentro del límite: máximo %s salgados/día, "
        + "con R$ %.2f disponibles al mes. Consulte a un contador sobre otro régimen o mejore el margen.")
        .formatted(anual - c.limite(), maxUnidades, maxGanancia));
    else if (anual > c.limite() * .8) informe.add("Ya usa más del 80% del límite anual: controle la facturación cada mes.");
    else informe.add("La facturación proyectada está dentro del límite.");
    if (reales.isEmpty()) informe.add("Sin ventas reales este mes. Registre cada día para comparar.");
    else {
      double prom = (double) suma / reales.size();
      informe.add("Promedio real: %.0f salgados/día en %d días registrados.".formatted(prom, reales.size()));
      if (necesarias != null && prom < necesarias)
        informe.add("Para cerrar la brecha: pruebe un segundo punto u horario de venta, pedidos por encargo y combos con bebida.");
    }
    informe.add("Plan de trabajo: producir según la demanda, anotar sobrantes, revisar el costo de insumos cada semana "
        + "y reservar primero el dinero de las cuotas.");
    informe.add("Antes de dejar su empleo: cumpla la meta con ventas reales durante varios meses seguidos y junte una reserva.");

    var r = new LinkedHashMap<String, Object>();
    r.put("unidades", u); r.put("necesarias", necesarias);
    r.put("factSalgados", fact); r.put("factExtras", extraFact);
    r.put("costoSalgados", costo); r.put("costoExtras", extraCosto);
    r.put("gananciaSalgados", fact - costo); r.put("gananciaExtras", extraFact - extraCosto);
    r.put("compromisos", compromisos); r.put("disponible", disponible);
    r.put("diaria", disponible / c.dias()); r.put("anualDisponible", disponible * 12);
    r.put("factAnual", anual); r.put("usoLimite", anual / c.limite() * 100);
    r.put("saldoLimite", c.limite() - anual); r.put("realAcum", realAcum);
    r.put("informe", informe);
    return r;
  }
}
