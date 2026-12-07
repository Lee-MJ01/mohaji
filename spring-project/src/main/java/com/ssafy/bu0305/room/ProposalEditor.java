package com.ssafy.bu0305.room;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.*;
import com.ssafy.bu0305.model.mapper.PlanItemMapper;
import com.ssafy.bu0305.room.ProposalDocument.Block;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
class ProposalEditor {
    private final PlanItemMapper places;
    private final ObjectMapper json;
    private static final Set<String> ITEM_FIELDS = Set.of("uid","attractionNo","place","stayMinutes","cost","memo","pinned","legMode","legChoice","visitTime");

    void apply(ProposalDocument doc, Map<String,Object> op) {
        if (op == null) throw invalid();
        switch (Objects.toString(op.get("type"), "")) {
            case "ADD_DAY" -> {
                if (doc.days.size() >= 10) throw ApiException.badRequest("여행방 계획안은 10일까지예요.");
                doc.days.add(new ArrayList<>());
                doc.dayStarts.add(null);
            }
            case "REMOVE_DAY" -> {
                int index = day(doc, op);
                if (doc.days.size() == 1) throw ApiException.badRequest("Day는 하나 이상 있어야 해요.");
                doc.days.remove(index);
                doc.dayStarts.remove(index);
            }
            case "SET_DAY_START" -> {
                String start = text(op,"start");
                if (start != null && !start.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) throw invalid();
                doc.dayStarts.set(day(doc,op), start);
            }
            case "SET_PLAN" -> fields(op.get("set"), doc.plan.keySet()).forEach(doc.plan::put);
            case "ADD_ITEM" -> {
                var itemFields = fields(op.get("item"), ITEM_FIELDS);
                encodeChoice(itemFields, "legChoice");
                PlanItem item = json.convertValue(itemFields, PlanItem.class);
                if (item.getUid() == null || all(doc).flatMap(b->b.items.stream()).anyMatch(i->item.getUid().equals(i.getUid()))) throw invalid();
                if ((item.getPlace()==null) == (item.getAttractionNo()==null)) throw invalid();
                if (item.getPlace()==null) {
                    var found = places.selectAreas(List.of(item.getAttractionNo()));
                    if (found.isEmpty()) throw ApiException.badRequest("없는 관광지예요.");
                    item.setAreaCode(found.getFirst().getAreaCode());
                    item.setSiGunGuCode(found.getFirst().getSiGunGuCode());
                }
                place(doc,item,map(op.get("to")));
            }
            case "MOVE_ITEM", "REMOVE_ITEM", "UPDATE_ITEM" -> {
                String uid = text(op,"uid");
                Block b = all(doc).filter(block->block.items.stream().anyMatch(i->Objects.equals(i.getUid(),uid))).findFirst().orElseThrow(ProposalEditor::gone);
                int idx = 0;
                while (!Objects.equals(b.items.get(idx).getUid(),uid)) idx++;
                PlanItem item = b.items.get(idx);
                if ("UPDATE_ITEM".equals(op.get("type"))) {
                    var set = map(op.get("set"));
                    if (set.containsKey("placeName")) {
                        String name = text(set,"placeName");
                        if (item.getPlace()==null || name==null || name.isBlank() || name.strip().length()>100) throw invalid();
                        item.getPlace().setName(name.strip());
                    }
                    var values = new LinkedHashMap<String,Object>();
                    for (String f : List.of("stayMinutes","cost","memo","pinned","legMode","legChoice","visitTime"))
                        if (set.containsKey(f)) values.put(f,set.get(f));
                    Object stay = values.get("stayMinutes");
                    if (stay != null && (!(stay instanceof Integer minutes) || minutes < 0 || minutes > 1440)) throw invalid();
                    encodeChoice(values, "legChoice");
                    json.updateValue(item, values);
                } else {
                    b.items.remove(idx);
                    if ("MOVE_ITEM".equals(op.get("type"))) place(doc,item,map(op.get("to")));
                }
            }
            case "SET_BLOCK_MODE" -> block(doc,text(op,"blockUid")).mode=text(op,"mode");
            case "MOVE_BLOCK" -> {
                Block b = block(doc,text(op,"blockUid"));
                var dest = doc.days.get(day(doc,op));
                doc.days.forEach(d->d.remove(b));
                insert(dest,b,text(op,"afterBlockUid"),v->v.uid);
            }
            case "REORDER_BLOCK" -> {
                Block b=block(doc,text(op,"blockUid"));
                if (!(op.get("order") instanceof List<?> order) || order.size()!=b.items.size() || new HashSet<>(order).size()!=order.size()) throw gone();
                Map<String,PlanItem> byUid=new HashMap<>();
                b.items.forEach(i->byUid.put(i.getUid(),i));
                List<PlanItem> items=new ArrayList<>();
                for (Object uid : order) {
                    PlanItem i=byUid.get(uid);
                    if (i==null) throw gone();
                    items.add(i);
                }
                b.items=items;
            }
            case "SET_TRANSIT" -> {
                Block b=block(doc,text(op,"toBlockUid"));
                if (op.get("transit")==null) doc.transits.remove(b.uid);
                else {
                    var values = new HashMap<>(map(op.get("transit")));
                    encodeChoice(values,"inChoice");
                    encodeChoice(values,"outChoice");
                    doc.transits.put(b.uid,json.convertValue(values,PlanTransit.class));
                }
            }
            default -> throw invalid();
        }
        doc.normalize();
    }

    private void encodeChoice(Map<String,Object> values,String field) {
        Object value = values.get(field);
        if (value instanceof Map<?,?>) values.put(field,json.writeValueAsString(value));
    }

    private void place(ProposalDocument doc, PlanItem item, Map<String,Object> to) {
        Integer sido=item.getPlace()==null ? item.getAreaCode() : item.getPlace().getSidoCode();
        Integer gugun=item.getPlace()==null ? item.getSiGunGuCode() : item.getPlace().getGugunCode();
        if (sido==null) throw invalid();
        if (to.containsKey("newBlock")) {
            var nb=map(to.get("newBlock"));
            Block b=new Block();
            b.uid=text(nb,"uid");
            if (b.uid==null || all(doc).anyMatch(x->b.uid.equals(x.uid))) throw invalid();
            b.sidoCode=sido;
            b.gugunCode=sido<=8 ? null : gugun;
            b.mode=text(nb,"mode");
            b.items.add(item);
            insert(doc.days.get(day(doc,nb)),b,text(nb,"afterBlockUid"),x->x.uid);
        } else {
            Block b=block(doc,text(to,"blockUid"));
            if (!ProposalDocument.key(sido,gugun).equals(ProposalDocument.key(b.sidoCode,b.gugunCode))) throw invalid();
            insert(b.items,item,text(to,"afterUid"),PlanItem::getUid);
        }
    }

    private static Stream<Block> all(ProposalDocument d) { return d.days.stream().flatMap(List::stream); }
    private static Block block(ProposalDocument d,String uid) {
        return all(d).filter(b->Objects.equals(b.uid,uid)).findFirst().orElseThrow(ProposalEditor::gone);
    }
    private static int day(ProposalDocument d,Map<String,Object> op) {
        if (!(op.get("dayNo") instanceof Integer n) || n<1 || n>d.days.size()) throw invalid();
        return n-1;
    }
    private static <T> void insert(List<T> list,T value,String after,Function<T,String> uid) {
        int index=0;
        if (after!=null) {
            while (index<list.size() && !after.equals(uid.apply(list.get(index)))) index++;
            index=Math.min(index+1,list.size());
        }
        list.add(index,value);
    }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> map(Object obj) {
        if (!(obj instanceof Map<?,?> m)) throw invalid();
        return (Map<String,Object>)m;
    }
    private static Map<String,Object> fields(Object obj,Set<String> keys) {
        var result=new HashMap<>(map(obj));
        result.keySet().retainAll(keys);
        return result;
    }
    private static String text(Map<String,Object> obj,String key) {
        Object v=obj.get(key);
        if (v!=null && !(v instanceof String)) throw invalid();
        return (String)v;
    }
    private static ApiException invalid() { return ApiException.badRequest("편집 값이나 장소의 지역을 확인해 주세요."); }
    private static ApiException gone() { return ApiException.conflict("그 사이 장소나 지역 블록이 바뀌었어요."); }
}
