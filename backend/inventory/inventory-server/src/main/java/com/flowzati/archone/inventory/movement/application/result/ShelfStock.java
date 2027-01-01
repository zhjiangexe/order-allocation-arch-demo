package com.flowzati.archone.inventory.movement.application.result;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.UUID;

/** 帳上應該還在架上的數量，依效期排序；已揀走、還沒出貨的不算。鍵可以是 {@code null}（沒有效期）。 */
public record ShelfStock(SequencedMap<LocalDate, Integer> quantities) {

    public ShelfStock {
        quantities = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(quantities));
    }

    /** 只在架上的貨被拿走或放上時改變；出貨不會，因為那些貨早就不在架上。 */
    public String version() {
        return UUID.nameUUIDFromBytes(quantities.toString().getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    /** 還有貨的效期；給數的人知道要分開數哪幾種。 */
    public List<LocalDate> expiryDates() {
        List<LocalDate> dates = new ArrayList<>();
        for (Map.Entry<LocalDate, Integer> entry : quantities.entrySet()) {
            if (entry.getValue() > 0) {
                dates.add(entry.getKey());
            }
        }
        return Collections.unmodifiableList(dates);
    }
}
