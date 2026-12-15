package minastex_pedidos;

import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import pack.utilities.CurrencyPack;
import pack.utilities.FormatterPack;
import pack.utilities.pdf.DataPdf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Maps the order domain to the data consumed by the versioned PDF template. */
final class OrderPdf {
    private static final String TEMPLATE = "/pdf/order.jsonc";
    private static final String SECTIONS = "/pdf/order-sections.jsonc";
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS).build();
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter
            .ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"));

    private OrderPdf() {
    }

    static void write(Store.Order order, Store.Company company, Path destination) throws IOException {
        Map<String, Object> values = data(order, company);
        DataPdf.write(destination, template(values), values);
    }

    /**
     * Selects the static layout fragments needed by one order and returns a plain DataPdf template.
     *
     * @param values order data, including the visibility flags derived by {@link #data}
     * @return JSON template containing no conditional elements
     * @throws IOException if a versioned layout resource or insertion point is missing
     */
    static String template(Map<String, ?> values) throws IOException {
        ObjectNode root;
        JsonNode sections;
        try (InputStream base = OrderPdf.class.getResourceAsStream(TEMPLATE);
             InputStream parts = OrderPdf.class.getResourceAsStream(SECTIONS)) {
            if (base == null || parts == null)
                throw new IOException("Layouts do pedido não encontrados: " + TEMPLATE + ", " + SECTIONS);
            root = (ObjectNode) JSON.readTree(base);
            sections = JSON.readTree(parts);
        }
        JsonNode data = JSON.valueToTree(values);
        List<String> companyParts = new ArrayList<>();
        if (data.path("company").path("hasLegal").asBoolean()) companyParts.add("companyLegal");
        if (data.path("company").path("hasAddress").asBoolean()) companyParts.add("companyAddress");
        if (data.path("company").path("hasContact").asBoolean()) companyParts.add("companyContact");
        root.set("pageHeader", insertAfter((ArrayNode) root.path("pageHeader"), "order-number", sections, companyParts));

        List<String> clientParts = new ArrayList<>();
        if (present(data.path("client").path("document"))) clientParts.add("clientDocument");
        if (present(data.path("client").path("phone"))) clientParts.add("clientPhone");
        if (present(data.path("client").path("email"))) clientParts.add("clientEmail");
        if (present(data.path("client").path("address"))) clientParts.add("clientAddress");
        ArrayNode body = insertAfter((ArrayNode) root.path("body"), "client-name", sections, clientParts);
        body = insertAfter(body, "items-table", sections,
                present(data.path("notes")) ? List.of("notes") : List.of());

        List<String> ending = new ArrayList<>();
        boolean commercial = data.path("hasCommercialInfo").asBoolean();
        if (commercial) ending.add("commercialHeader");
        if (data.path("podeExibirPagamento").asBoolean()) ending.add("payment");
        if (data.path("podeExibirFrete").asBoolean()) ending.add("freight");
        if (data.path("podeExibirPrazo").asBoolean()) ending.add("paymentTerm");
        if (present(data.path("pickup"))) ending.add("pickup");
        if (present(data.path("peso"))) ending.add("weight");
        if (data.path("showBank").asBoolean()) {
            ending.add("bank");
            if (data.path("podeExibirPix").asBoolean()) ending.add("pix");
        }
        root.set("body", insertAfter(body, "order-total", sections, ending));
        stripSlots((ArrayNode) root.path("pageHeader"));
        stripSlots((ArrayNode) root.path("body"));
        return JSON.writeValueAsString(root);
    }

    /** @return true when the rendered string has content. */
    private static boolean present(JsonNode value) {
        return !value.asText("").isBlank();
    }

    /** Inserts selected static elements immediately after the stable base element ID. */
    private static ArrayNode insertAfter(ArrayNode base, String id, JsonNode catalog,
                                         List<String> selected) throws IOException {
        ArrayNode result = JSON.createArrayNode();
        boolean found = false;
        for (JsonNode element : base) {
            result.add(element);
            if (!id.equals(element.path("layoutSlot").asText())) continue;
            found = true;
            for (String name : selected) {
                JsonNode section = catalog.path(name);
                if (!section.isArray()) throw new IOException("Seção PDF ausente: " + name);
                section.forEach(result::add);
            }
        }
        if (!found) throw new IOException("Ponto de inserção PDF ausente: " + id);
        return result;
    }

    /** Removes composition markers before the template reaches DataPdf. */
    private static void stripSlots(ArrayNode elements) {
        for (JsonNode element : elements)
            if (element instanceof ObjectNode object) object.remove("layoutSlot");
    }

    /**
     * Prepara valores e indicadores de presença para a composição do template PDF.
     *
     * @param order pedido usado para valores e regras opcionais
     * @param company dados da empresa exibidos no cabeçalho
     * @return dados simples consumidos pelo DataPdf
     */
    private static Map<String, Object> data(Store.Order order, Store.Company company) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("title", "MINASTEX - Pedido Nº " + order.number + " · " + order.date);
        data.put("order", Map.of(
                "label", "PEDIDO",
                "number", "Nº " + order.number,
                "date", longDate(order.date)
        ));
        data.put("company", Map.of(
                "logo", value(company.logo),
                "name", value(company.name),
                "legalLine", legalLine(company),
                "phone", companyPhone(company.phone),
                "email", value(company.email),
                "website", value(company.website),
                "address", value(company.address),
                "hasLegal", !legalLine(company).isBlank(),
                "hasContact", !value(company.phone).isBlank() || !value(company.email).isBlank(),
                "hasAddress", !value(company.address).isBlank()
        ));
        data.put("client", Map.of(
                "name", value(order.clientName),
                "document", FormatterPack.formatCpfCnpj(order.clientDocument),
                "phone", FormatterPack.formatPhone(order.clientPhone),
                "email", value(order.clientEmail),
                "address", value(order.clientAddress)
        ));
        data.put("hasClientContacts", !value(order.clientDocument).isBlank()
                || !value(order.clientPhone).isBlank() || !value(order.clientEmail).isBlank());
        data.put("items", items(order));
        data.put("subtotal", Money.money(Store.subtotal(order)));
        data.put("ipiLabel", "IPI (" + order.ipiPercent.toPlainString() + "%)");
        data.put("ipi", Money.money(Store.ipi(order)));
        data.put("total", Money.money(Store.total(order)));
        data.put("peso", value(order.weight));
        data.put("payment", value(order.payment));
        data.put("frete", value(order.freight).isBlank() ? ""
                : CurrencyPack.toBRLCurrency(CurrencyPack.deCentavosParaReal(order.freight)));
        data.put("prazo", value(order.paymentTerm));
        data.put("hasCommercialInfo", !value(order.payment).isBlank()
                || !value(order.freight).isBlank() || !value(order.paymentTerm).isBlank());
        data.put("podeExibirPagamento", !value(order.payment).isBlank());
        data.put("podeExibirFrete", !value(order.freight).isBlank());
        data.put("podeExibirPrazo", !value(order.paymentTerm).isBlank());
        data.put("pickup", value(order.pickupDate));
        data.put("notes", value(order.notes));
        data.put("showBank", order.includeBank && !order.bankText.isBlank());
        data.put("podeExibirPix", order.includeBank && !order.bankText.isBlank()
                && !value(order.pixAccount).isBlank());
        data.put("bankText", value(order.bankText));
        data.put("pix", value(order.pixAccount));
        return data;
    }

    private static List<Map<String, String>> items(Store.Order order) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (Store.Group group : order.groups) {
            for (Store.Item item : group.items) rows.add(item(item, group));
        }
        return rows;
    }

    private static Map<String, String> item(Store.Item item, Store.Group group) {
        return Map.of(
                "description", value(group.materialName) + " · " + item.length.toPlainString()
                        + " × " + item.width.toPlainString() + " m",
                "quantity", item.quantity + (item.quantity == 1 ? " peça" : " peças"),
                "area", Money.area(Store.area(item)),
                "squareMeterPrice", Money.money(group.price),
                "value", Money.money(Store.itemValue(item, group))
        );
    }

    private static String longDate(String value) {
        try { return LocalDate.parse(value).format(LONG_DATE); }
        catch (DateTimeParseException ignored) { return value(value); }
    }

    private static String legalLine(Store.Company company) {
        String document = FormatterPack.formatCnpj(company.document);
        return value(company.legalName) + (document.isBlank() ? "" : " - " + document);
    }

    private static String companyPhone(String phone) {
        String clean = value(phone);
        return clean.replaceAll("\\D", "").length() <= 11 ? FormatterPack.formatPhone(clean) : clean;
    }

    private static String join(String... values) {
        return java.util.Arrays.stream(values).filter(value -> value != null && !value.isBlank())
                .map(String::trim).collect(java.util.stream.Collectors.joining("   "));
    }

    private static String value(String value) {
        return value == null ? "" : value.trim();
    }
}
