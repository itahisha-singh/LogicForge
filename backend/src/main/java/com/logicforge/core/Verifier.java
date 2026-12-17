package com.logicforge.core;

import java.util.*;
import static com.logicforge.core.Model.*;

/** Deterministic bounded explicit-state verifier. The UI never supplies executable code. */
public final class Verifier {
    public static final int MAX_SCENARIOS=256, MAX_STATES=2400, MAX_RULE_ROUNDS=64, MAX_FINDINGS=300;
    public record Step(String node, String action, Map<String,String> values, List<String> firedRules) {}
    public record Finding(String type, String node, String detail, Map<String,String> initial,
                          List<Step> witness, List<String> rules, String suggestion) {}
    public record Report(int scenarios, long possibleScenarios, int states, int edges, boolean complete,
                         int findingsOmitted, long elapsedMs, List<String> unreachable, List<Finding> findings) {}
    private record State(String node, Map<String,String> values) {}
    private record Parent(State previous, Step step) {}
    private record Settled(Map<String,String> values, List<String> rules, String type, String message) {}
    private record Edge(State target, Step step) {}
    private static final class Run {
        int scenarios,states,edges,omitted; boolean complete=true;
        final Set<String> seenNodes=new HashSet<>();
        final Map<String,Finding> findings=new LinkedHashMap<>();
        void add(Finding f) {
            String key=f.type()+"|"+f.node()+"|"+f.detail()+"|"+f.rules();
            Finding old=findings.get(key);
            if(old!=null) { if(f.witness().size()<old.witness().size()) findings.put(key,f); return; }
            if(findings.size()>=MAX_FINDINGS) { omitted++; return; }
            findings.put(key,f);
        }
    }
    public Report verify(Model model) { return verify(model,null); }
    public Report verifyScenario(Model model, Map<String,String> initial) {
        model.validate(); model.values(initial);
        check(initial.keySet().equals(model.domains().keySet()),"Scenario must assign every field");
        return verify(model,Map.copyOf(initial));
    }
    private Report verify(Model m,Map<String,String> only) {
        long start=System.nanoTime(); m.validate();
        long total=1;
        for(List<String> vals:m.domains().values()) total*=vals.size(); // max 12^12 fits long
        List<Map<String,String>> scenarios=new ArrayList<>();
        if(only!=null) { scenarios.add(only); total=1; }
        else enumerate(new ArrayList<>(new TreeMap<>(m.domains()).entrySet()),0,new TreeMap<>(),scenarios);
        Run r=new Run();
        if(total>scenarios.size()) r.complete=false;
        for(Map<String,String> initial:scenarios) {
            if(r.states>=MAX_STATES) { r.complete=false; break; }
            r.scenarios++; explore(m,initial,r);
        }
        List<String> unreachable=r.complete?m.nodes().stream().map(Node::id).filter(n->!r.seenNodes.contains(n)).toList():List.of();
        return new Report(r.scenarios,total,r.states,r.edges,r.complete,r.omitted,
            (System.nanoTime()-start)/1_000_000,unreachable,List.copyOf(r.findings.values()));
    }
    private void enumerate(List<Map.Entry<String,List<String>>> fields,int index,Map<String,String> values,List<Map<String,String>> out) {
        if(out.size()>=MAX_SCENARIOS) return;
        if(index==fields.size()) { out.add(snapshot(values)); return; }
        var e=fields.get(index);
        for(String v:e.getValue()) { values.put(e.getKey(),v); enumerate(fields,index+1,values,out); if(out.size()>=MAX_SCENARIOS) break; }
        values.remove(e.getKey());
    }
    private static Map<String,String> snapshot(Map<String,String> values) { return Collections.unmodifiableMap(new TreeMap<>(values)); }
    private static boolean matches(Map<String,String> condition,Map<String,String> state) {
        return condition.entrySet().stream().allMatch(e->Objects.equals(state.get(e.getKey()),e.getValue()));
    }
    /** Apply all matching rules simultaneously, repeat to fixed point; contradictory writes fail. */
    private Settled settle(List<Rule> rules,Map<String,String> initial) {
        Map<String,String> current=snapshot(initial);
        Set<Map<String,String>> visited=new HashSet<>(); visited.add(current);
        Set<String> fired=new TreeSet<>();
        for(int round=0;round<MAX_RULE_ROUNDS;round++) {
            Map<String,String> writes=new TreeMap<>(), owners=new HashMap<>();
            for(Rule rule:rules) if(matches(rule.when(),current)) {
                fired.add(rule.id());
                for(var e:rule.set().entrySet()) {
                    String existing=writes.putIfAbsent(e.getKey(),e.getValue());
                    if(existing!=null && !existing.equals(e.getValue())) {
                        return new Settled(current,List.of(owners.get(e.getKey()),rule.id()),"RULE_COLLISION",
                            e.getKey()+" is assigned both "+existing+" and "+e.getValue()+" in one rule round");
                    }
                    owners.putIfAbsent(e.getKey(),rule.id());
                }
            }
            Map<String,String> next=new TreeMap<>(current); next.putAll(writes); next=snapshot(next);
            if(next.equals(current)) return new Settled(current,List.copyOf(fired),null,null);
            if(!visited.add(next)) return new Settled(next,List.copyOf(fired),"RULE_OSCILLATION","Rules repeat an earlier valuation without stabilizing");
            current=next;
        }
        return new Settled(current,List.copyOf(fired),"RULE_LIMIT","Rule fixed point not reached within "+MAX_RULE_ROUNDS+" rounds; result inconclusive");
    }
    private void explore(Model m,Map<String,String> initial,Run r) {
        Map<String,List<Transition>> outgoing=new HashMap<>();
        for(Transition t:m.transitions()) outgoing.computeIfAbsent(t.from(),k->new ArrayList<>()).add(t);
        Set<String> terminals=new HashSet<>(); m.nodes().stream().filter(Node::terminal).forEach(n->terminals.add(n.id()));
        Settled first=settle(m.rules(),initial);
        Step firstStep=new Step(m.start(),"Initialize scenario",first.values(),first.rules());
        if(first.type()!=null) { r.states++; r.seenNodes.add(m.start()); ruleFailure(r,initial,m.start(),List.of(firstStep),first); return; }
        State root=new State(m.start(),first.values());
        Map<State,Parent> parents=new LinkedHashMap<>(); parents.put(root,new Parent(null,firstStep));
        Map<State,List<Edge>> graph=new LinkedHashMap<>();
        ArrayDeque<State> queue=new ArrayDeque<>(); queue.add(root); r.states++;
        while(!queue.isEmpty()) {
            State s=queue.remove(); r.seenNodes.add(s.node()); List<Edge> edges=new ArrayList<>(); graph.put(s,edges);
            for(Invariant invariant:m.invariants()) if(("*".equals(invariant.at()) || invariant.at().equals(s.node())) && matches(invariant.when(),s.values()) && !matches(invariant.require(),s.values())) {
                r.add(new Finding("INVARIANT_VIOLATION",s.node(),"Invariant "+invariant.id()+" requires "+new TreeMap<>(invariant.require()),initial,path(s,parents),rulesIn(path(s,parents)),"Review the rule effects and workflow transition against invariant "+invariant.id()+"."));
            }
            if(terminals.contains(s.node())) continue;
            List<Transition> all=outgoing.getOrDefault(s.node(),List.of());
            List<Transition> allowed=all.stream().filter(t->matches(t.guard(),s.values())).toList();
            if(allowed.isEmpty()) {
                List<Step> witness=path(s,parents);
                // Ablation: replay this exact transition path without rules, to establish the interaction.
                boolean cross=blockedByRules(m,initial,witness,s.node(),all);
                r.add(new Finding(cross?"CROSS_LAYER_BLOCK":"WORKFLOW_DEADLOCK",s.node(),
                    all.isEmpty()?"Non-terminal node has no outgoing transition":"Every outgoing guard is false: "+all.stream().map(Transition::id).toList(),
                    initial,witness,rulesIn(witness),cross?"Review guard conditions or add a safe exception path for rule-altered values.":"Add a valid outgoing transition or mark the state terminal if appropriate."));
            }
            for(Transition t:allowed) {
                Map<String,String> next=new TreeMap<>(s.values()); next.putAll(t.set());
                Settled q=settle(m.rules(),next);
                Step step=new Step(t.to(),t.id(),q.values(),q.rules());
                if(q.type()!=null) { var trace=new ArrayList<>(path(s,parents)); trace.add(step); r.seenNodes.add(t.to()); ruleFailure(r,initial,t.to(),trace,q); continue; }
                State target=new State(t.to(),q.values());
                if(!parents.containsKey(target)) {
                    if(r.states>=MAX_STATES) { r.complete=false; continue; }
                    parents.put(target,new Parent(s,step)); queue.add(target); r.states++;
                }
                edges.add(new Edge(target,step)); r.edges++;
            }
        }
        // Iterative DFS detects a reachable cycle in the fully valued state graph.
        findCycle(root,graph,parents,initial,r);
    }
    private boolean blockedByRules(Model m,Map<String,String> initial,List<Step> path,String node,List<Transition> outgoing) {
        if(rulesIn(path).isEmpty()) return false;
        Map<String,String> values=new TreeMap<>(initial); String current=m.start();
        for(int i=1;i<path.size();i++) {
            String action=path.get(i).action();
            Transition t=m.transitions().stream().filter(x->x.id().equals(action)).findFirst().orElse(null);
            if(t==null || !t.from().equals(current) || !matches(t.guard(),values)) return false;
            values.putAll(t.set()); current=t.to();
        }
        return current.equals(node) && outgoing.stream().anyMatch(t->matches(t.guard(),values));
    }
    private void ruleFailure(Run r,Map<String,String> initial,String node,List<Step> path,Settled q) {
        if(q.type().equals("RULE_LIMIT")) r.complete=false;
        String suggestion=switch(q.type()) {
            case "RULE_COLLISION" -> "Make the conflicting conditions mutually exclusive or agree on a single assignment.";
            case "RULE_OSCILLATION" -> "Break the feedback loop or make the updates converge to a stable value.";
            default -> "Reduce rule dependencies or raise the verification bound cautiously.";
        };
        r.add(new Finding(q.type(),node,q.message(),initial,List.copyOf(path),q.rules(),suggestion));
    }
    private static List<Step> path(State target,Map<State,Parent> parents) {
        LinkedList<Step> path=new LinkedList<>();
        for(State s=target;s!=null;) { Parent p=parents.get(s); path.addFirst(p.step()); s=p.previous(); }
        return List.copyOf(path);
    }
    private static List<String> rulesIn(List<Step> steps) {
        Set<String> ids=new TreeSet<>(); steps.forEach(s->ids.addAll(s.firedRules())); return List.copyOf(ids);
    }
    private record Frame(State state, Iterator<Edge> iterator) {}
    private void findCycle(State root,Map<State,List<Edge>> graph,Map<State,Parent> parents,Map<String,String> initial,Run r) {
        Map<State,Integer> color=new HashMap<>();
        Map<State,Step> dfsEntry=new HashMap<>();
        List<Frame> stack=new ArrayList<>(); stack.add(new Frame(root,graph.getOrDefault(root,List.of()).iterator())); color.put(root,1);
        while(!stack.isEmpty()) {
            Frame f=stack.get(stack.size()-1);
            if(!f.iterator().hasNext()) { color.put(f.state(),2); stack.remove(stack.size()-1); continue; }
            Edge e=f.iterator().next();
            int c=color.getOrDefault(e.target(),0);
            if(c==0) { color.put(e.target(),1); dfsEntry.put(e.target(),e.step()); stack.add(new Frame(e.target(),graph.getOrDefault(e.target(),List.of()).iterator())); }
            else if(c==1) {
                var trace=new ArrayList<>(path(e.target(),parents));
                boolean inside=false;
                for(Frame frame:stack) {
                    if(inside) trace.add(dfsEntry.get(frame.state()));
                    if(frame.state().equals(e.target())) inside=true;
                }
                trace.add(e.step());
                r.add(new Finding("POSSIBLE_WORKFLOW_LOOP",e.target().node(),"Reachable cycle returns to the same node and field values; an exit may still exist",initial,List.copyOf(trace),rulesIn(trace),"Add a guard or bounded counter that forces progress; check whether an exit remains reachable."));
                return; // one concrete cycle witness per scenario
            }
        }
    }
}
