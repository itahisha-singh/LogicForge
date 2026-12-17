package com.logicforge.core;
import java.util.*;

/** A finite-state rule language. Conditions are conjunctions of exact enum-value matches. */
public record Model(String name, Map<String,List<String>> domains, List<Rule> rules,
                    String start, List<Node> nodes, List<Transition> transitions, List<Invariant> invariants) {
    public record Rule(String id, String name, Map<String,String> when, Map<String,String> set) {}
    public record Node(String id, String label, boolean terminal) {}
    public record Transition(String id, String from, String to, String label,
                             Map<String,String> guard, Map<String,String> set) {}
    public record Invariant(String id, String at, Map<String,String> when, Map<String,String> require) {}

    public void validate() {
        check(name != null && !name.isBlank(), "Name is required");
        check(domains != null && domains.size() <= 12, "At most 12 fields");
        domains.forEach((k,v) -> {
            check(k != null && !k.isBlank() && k.length() <= 64, "Invalid field name");
            check(v != null && !v.isEmpty() && v.size() <= 12 && v.stream().allMatch(x -> x != null && !x.isBlank() && x.length() <= 100) && new HashSet<>(v).size()==v.size(), "Invalid domain: "+k);
        });
        check(nodes != null && !nodes.isEmpty() && nodes.size() <= 80, "1–80 workflow states required");
        check(rules != null && rules.size() <= 80 && transitions != null && transitions.size() <= 200 && invariants != null && invariants.size() <= 80, "Too many rules, transitions or invariants");
        Set<String> ids = new HashSet<>();
        for (Node n:nodes) { check(n != null && validId(n.id()) && ids.add(n.id()),"Duplicate/invalid node ID"); check(n.label()!=null,"Missing node label"); }
        check(ids.contains(start),"Start node not found");
        check(nodes.stream().anyMatch(Node::terminal),"At least one terminal node required");
        Set<String> labels = new HashSet<>();
        for (Rule r:rules) { check(r != null && validId(r.id()) && labels.add(r.id()),"Duplicate/invalid rule ID"); check(r.name()!=null,"Missing rule name"); values(r.when()); values(r.set()); check(!r.set().isEmpty(),"Rule has no effect: "+r.id()); }
        labels.clear();
        for (Transition t:transitions) { check(t != null && validId(t.id()) && labels.add(t.id()),"Duplicate/invalid transition ID"); check(ids.contains(t.from()) && ids.contains(t.to()),"Unknown transition endpoint"); check(t.label()!=null,"Missing transition label"); check(nodes.stream().noneMatch(n->n.id().equals(t.from()) && n.terminal()),"Terminal nodes cannot have outgoing transitions"); values(t.guard()); values(t.set()); }
        labels.clear();
        for (Invariant i:invariants) { check(i != null && validId(i.id()) && labels.add(i.id()),"Duplicate/invalid invariant ID"); check("*".equals(i.at()) || ids.contains(i.at()),"Unknown invariant state"); values(i.when()); values(i.require()); }
    }
    public void values(Map<String,String> map) {
        check(map != null,"Conditions/effects must be objects");
        map.forEach((k,v)->check(domains.containsKey(k) && domains.get(k).contains(v),"Unknown field or value: "+k+"="+v));
    }
    private static boolean validId(String id) { return id != null && id.matches("[A-Za-z0-9_-]{1,64}"); }
    public static void check(boolean valid,String message) { if(!valid) throw new IllegalArgumentException(message); }
}
