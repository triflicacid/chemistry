package com.ruben.chemistry.formula;

import com.ruben.chemistry.canonical.CanonicalRanker;
import com.ruben.chemistry.canonical.Ranker;
import com.ruben.chemistry.canonical.Ranking;
import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Elements;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.util.IdentitySet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Serialises a {@link Molecule} to a condensed structural formula, e.g. {@code CH3CH2OH} for ethanol.
 *
 * <p>Optionally collapses repeats, so hexane is {@code CH3(CH2)4CH3} and tetrachloromethane {@code CCl4}.
 * Output follows insertion order unless a {@link Ranker} is set, which makes it deterministic.
 */
public final class CondensedFormulaWriter
{
    private static final String WILDCARD = "*";

    /** The bond symbol for a bond with none to write, and a root atom's absent arriving bond. */
    private static final char NO_SYMBOL = '\0';

    /** The default shortest run collapsed into a repeat group. */
    private static final int DEFAULT_MINIMUM_REPEAT = 2;

    private final Molecule molecule;

    /** The atoms reached so far, cleared between the two passes. */
    private final Set<Atom> visited = IdentitySet.of();

    /** The ring-closure number of each bond written as a pair of markers. */
    private final Map<Bond, Integer> ringNumberOfBond = new IdentityHashMap<>();

    /** The ring-closure bonds to write markers for at each atom, in the order found. */
    private final Map<Atom, List<Bond>> ringBondsOfAtom = new IdentityHashMap<>();

    private int nextRingNumber = 1;
    private boolean renderBondSymbols = true;
    private boolean unicode;
    private boolean collapseRepeats = true;
    private int minimumRepeat = DEFAULT_MINIMUM_REPEAT;
    private ElementOrder elementOrder = ElementOrder.CONVENTIONAL;
    private IsotopeStyle isotopeStyle = IsotopeStyle.MASS_NUMBER;
    private Ranker ranker;
    private Ranking ranking;

    public CondensedFormulaWriter(Molecule molecule)
    {
        this.molecule = molecule;
    }

    public boolean isRenderBondSymbols()
    {
        return renderBondSymbols;
    }

    /** Chooses whether multiple bonds are marked, ethene as {@code CH2=CH2} or {@code CH2CH2}. */
    public CondensedFormulaWriter setRenderBondSymbols(boolean renderBondSymbols)
    {
        this.renderBondSymbols = renderBondSymbols;
        return this;
    }

    public boolean isUnicode()
    {
        return unicode;
    }

    /** Chooses whether counts and charges are written as subscripts and superscripts. */
    public CondensedFormulaWriter setUnicode(boolean unicode)
    {
        this.unicode = unicode;
        return this;
    }

    public ElementOrder getElementOrder()
    {
        return elementOrder;
    }

    /** Chooses the element order for a group with nothing before it in its fragment. */
    public CondensedFormulaWriter setElementOrder(ElementOrder elementOrder)
    {
        this.elementOrder = elementOrder;
        return this;
    }

    public IsotopeStyle getIsotopeStyle()
    {
        return isotopeStyle;
    }

    public CondensedFormulaWriter setIsotopeStyle(IsotopeStyle isotopeStyle)
    {
        this.isotopeStyle = isotopeStyle;
        return this;
    }

    public boolean isCollapseRepeats()
    {
        return collapseRepeats;
    }

    /** Chooses whether runs of interchangeable groups are collapsed, hexane as {@code CH3(CH2)4CH3} or {@code CH3CH2CH2CH2CH2CH3}. */
    public CondensedFormulaWriter setCollapseRepeats(boolean collapseRepeats)
    {
        this.collapseRepeats = collapseRepeats;
        return this;
    }

    public int getMinimumRepeat()
    {
        return minimumRepeat;
    }

    /**
     * Sets the shortest run to collapse, which must also save characters, so butane stays {@code CH3CH2CH2CH3}.
     *
     * @param minimumRepeat at least two
     * @throws IllegalArgumentException if {@code minimumRepeat} is below two
     */
    public CondensedFormulaWriter setMinimumRepeat(int minimumRepeat)
    {
        if (minimumRepeat < 2)
        {
            throw new IllegalArgumentException("a repeat group stands for at least two groups: " + minimumRepeat);
        }
        this.minimumRepeat = minimumRepeat;
        return this;
    }

    public Ranker getRanker()
    {
        return ranker;
    }

    /** Sets the ranker driving atom and branch order, or {@code null} for insertion order. */
    public CondensedFormulaWriter setRanker(Ranker ranker)
    {
        this.ranker = ranker;
        return this;
    }

    /** Writes a molecule in insertion order, separating disconnected fragments by {@code .}. */
    public static String write(Molecule molecule)
    {
        return new CondensedFormulaWriter(molecule).write();
    }

    /** Writes a molecule ordered by a {@link CanonicalRanker}, separating disconnected fragments by {@code .}. */
    public static String writeCanonical(Molecule molecule)
    {
        return new CondensedFormulaWriter(molecule).setRanker(new CanonicalRanker()).write();
    }

    /** Writes the molecule, separating disconnected fragments by {@code .}. */
    public String write()
    {
        ranking = ranker == null ? null : ranker.rank(molecule);

        visited.clear();
        ringNumberOfBond.clear();
        nextRingNumber = 1;
        molecule.atoms().forEach(atom -> ringBondsOfAtom.put(atom, new ArrayList<>()));

        List<Atom> roots = rootAtoms();

        // first pass assigns ring numbers
        for (Atom atom : roots)
        {
            if (!visited.contains(atom))
            {
                discoverRingClosures(atom);
            }
        }

        // second pass emits text
        visited.clear();

        StringBuilder text = new StringBuilder();
        for (Atom atom : roots)
        {
            // an unvisited atom belongs to a fragment nothing written so far reaches
            if (!visited.contains(atom))
            {
                if (!text.isEmpty())
                {
                    text.append('.');
                }
                text.append(renderChain(trace(atom), true));
            }
        }
        return text.toString();
    }

    private List<Atom> rootAtoms()
    {
        if (ranking == null)
        {
            return molecule.atoms();
        }
        return ranking.atomsByAscendingRank();
    }

    /** Returns the atom's incident bonds, in rank order if there is a ranking. */
    private List<Bond> orderedBondsOf(Atom atom)
    {
        List<Bond> bonds = molecule.bondsOf(atom);
        return ranking == null ? bonds : Ranking.bondsByAscendingRank(ranking, atom, bonds);
    }

    /** Depth-first traversal that numbers the ring-closing bonds that reach an already-visited atom. */
    private void discoverRingClosures(Atom root)
    {
        Deque<Visit> stack = new ArrayDeque<>();
        visited.add(root);
        stack.push(new Visit(root, null, orderedBondsOf(root)));

        while (!stack.isEmpty())
        {
            Visit visit = stack.peek();
            Bond bond = visit.nextBond();
            if (bond == null)
            {
                stack.pop();
                continue;
            }
            if (bond == visit.arrivingBond())
            {
                continue;
            }

            Atom neighbour = bond.getOther(visit.atom());
            if (!visited.contains(neighbour))
            {
                visited.add(neighbour);
                stack.push(new Visit(neighbour, bond, orderedBondsOf(neighbour)));
                continue;
            }

            // reached earlier by another path, so this bond closes a ring
            if (!ringNumberOfBond.containsKey(bond))
            {
                ringNumberOfBond.put(bond, nextRingNumber++);
                ringBondsOfAtom.get(visit.atom()).add(bond);
                ringBondsOfAtom.get(neighbour).add(bond);
            }
        }
    }

    /** Depth-first traversal that records the structure reached from an atom, writing nothing. */
    private Node trace(Atom root)
    {
        Deque<Visit> stack = new ArrayDeque<>();
        visited.add(root);
        stack.push(new Visit(root, null, orderedBondsOf(root)));
        Node traced = null;

        while (!stack.isEmpty())
        {
            Visit visit = stack.peek();
            Bond bond = visit.nextBond();
            if (bond == null)
            {
                traced = nodeOf(visit);
                stack.pop();
                if (!stack.isEmpty())
                {
                    stack.peek().addChild(traced);
                }
                continue;
            }

            // ring bonds are written as markers, so they lead nowhere new
            if (bond == visit.arrivingBond() || ringNumberOfBond.containsKey(bond))
            {
                continue;
            }

            Atom neighbour = bond.getOther(visit.atom());
            visited.add(neighbour);
            stack.push(new Visit(neighbour, bond, orderedBondsOf(neighbour)));
        }
        return traced;
    }

    private Node nodeOf(Visit visit)
    {
        List<Bond> ringBonds = ringBondsOfAtom.get(visit.atom());
        boolean matchable = !visit.atom().aromatic() && ringBonds.isEmpty();
        for (Node child : visit.children())
        {
            matchable &= child.matchable();
        }
        return new Node(visit.atom(), visit.arrivingBond(), ringBonds, visit.children(), matchable);
    }

    /** Writes a chain, continuing along one branch of each atom, and collapses runs of interchangeable segments. */
    private String renderChain(Node start, boolean leadsFragment)
    {
        List<Segment> segments = new ArrayList<>();
        Node node = start;

        while (node != null)
        {
            List<BranchRun> branches = groupBranches(node.children());

            // a branch standing on its own can carry the chain onwards; one in a run stays with its group
            int continuation = -1;
            for (int i = 0; i < branches.size(); i++)
            {
                if (branches.get(i).count() == 1)
                {
                    continuation = i;
                }
            }
            Node next = continuation < 0 ? null : branches.remove(continuation).branch();

            boolean leading = leadsFragment && segments.isEmpty();
            boolean branchesFirst = leading && next != null;
            segments.add(new Segment(node, branches, leading, matchable(node, branches),
                renderSegment(node, branches, leading, branchesFirst)));
            node = next;
        }
        return joinSegments(segments);
    }

    /** Gathers an atom's branches into runs of interchangeable ones, in traced order. */
    private List<BranchRun> groupBranches(List<Node> children)
    {
        List<BranchRun> runs = new ArrayList<>();
        if (!collapseRepeats)
        {
            children.forEach(child -> runs.add(new BranchRun(child, 1)));
            return runs;
        }

        boolean[] grouped = new boolean[children.size()];
        for (int i = 0; i < children.size(); i++)
        {
            if (grouped[i])
            {
                continue;
            }

            int count = 1;
            // a later match still joins this run, so interchangeable branches need not be adjacent
            for (int j = i + 1; j < children.size(); j++)
            {
                if (!grouped[j] && interchangeable(children.get(i), children.get(j)))
                {
                    grouped[j] = true;
                    count++;
                }
            }
            runs.add(new BranchRun(children.get(i), count));
        }
        return runs;
    }

    /**
     * Writes one chain position: its atom, ring markers and branches.
     *
     * @param branches the branches hanging off it, the chain's continuation removed
     * @param leading whether nothing is written before {@code node} within its fragment
     * @param branchesFirst whether a collapsed branch group is written ahead of the atom
     */
    private String renderSegment(Node node, List<BranchRun> branches, boolean leading, boolean branchesFirst)
    {
        StringBuilder text = new StringBuilder();
        appendBondSymbol(text, arrivingSymbol(node));

        // a collapsed group reads better ahead of its atom when the chain carries on, as in (CH3)2CHOH
        if (branchesFirst)
        {
            branches.stream().filter(this::isCollapsed).forEach(run -> text.append(renderBranch(run)));
        }

        text.append(groupOf(node.atom(), leading));
        for (Bond ringBond : node.ringBonds())
        {
            appendBondSymbol(text, bondSymbol(ringBond));
            text.append('%').append(ringNumberOfBond.get(ringBond));
        }

        for (BranchRun run : branches)
        {
            if (!branchesFirst || !isCollapsed(run))
            {
                text.append(renderBranch(run));
            }
        }
        return text.toString();
    }

    /** Returns whether the position can stand for an interchangeable one. */
    private boolean matchable(Node node, List<BranchRun> branches)
    {
        if (node.atom().aromatic() || !node.ringBonds().isEmpty())
        {
            return false;
        }

        for (BranchRun run : branches)
        {
            if (!run.branch().matchable())
            {
                return false;
            }
        }
        return true;
    }

    /** Returns whether the run is written once with a count rather than branch by branch. */
    private boolean isCollapsed(BranchRun run)
    {
        return collapseRepeats && run.count() >= minimumRepeat;
    }

    /** Writes a run of interchangeable branches, e.g. {@code (CH3)2}, {@code Cl4} or a lone {@code (OH)}. */
    private String renderBranch(BranchRun run)
    {
        String branch = renderChain(run.branch(), false);
        if (!isCollapsed(run))
        {
            // nothing resumes through a branch, so each one is bracketed in turn
            return ("(" + branch + ")").repeat(run.count());
        }
        if (takesCountDirectly(run.branch()))
        {
            return branch + countText(run.count());
        }
        return "(" + branch + ")" + countText(run.count());
    }

    /** Returns whether a count can follow the branch without brackets. */
    private boolean takesCountDirectly(Node branch)
    {
        // only a bare element symbol keeps the count unambiguous: CCl4, but (CH3)4 and (CH)4 need brackets
        return branch.children().isEmpty()
                && branch.ringBonds().isEmpty()
                && branch.atom().charge() == 0
                && molecule.totalHydrogenCount(branch.atom()) == 0
                && arrivingSymbol(branch) == NO_SYMBOL;
    }

    /** Joins a chain's segments, writing each run of interchangeable ones as a repeat group. */
    private String joinSegments(List<Segment> segments)
    {
        // a chain too short to hold a repeat group has nothing to find
        RepeatIndex repeats = collapseRepeats && segments.size() >= 2 * minimumRepeat
            ? indexRepeats(segments)
            : null;

        StringBuilder text = new StringBuilder();
        int index = 0;
        while (index < segments.size())
        {
            int period = repeats == null ? 0 : repeatPeriod(repeats, index);
            if (period == 0)
            {
                text.append(segments.get(index).text());
                index++;
                continue;
            }

            int count = repeats.repeatCount(index, period);
            text.append('(');
            for (int i = 0; i < period; i++)
            {
                text.append(segments.get(index + i).text());
            }
            text.append(')').append(countText(count));
            index += period * count;
        }
        return text.toString();
    }

    /** Sorts a chain's segments into classes of interchangeable ones for repeat detection. */
    private RepeatIndex indexRepeats(List<Segment> segments)
    {
        int size = segments.size();
        int[] classOf = new int[size];
        int[] representativeOf = new int[size];
        int[] nextClassOfSameText = new int[size];
        int[] textEnd = new int[size + 1];
        boolean[] canStartGroup = new boolean[size];
        Map<String, Integer> classByText = new HashMap<>();
        int classes = 0;

        for (int index = 0; index < size; index++)
        {
            Segment segment = segments.get(index);
            textEnd[index + 1] = textEnd[index] + segment.text().length();
            // a group opening with a bond symbol would read as a branch off the previous group
            canStartGroup[index] = arrivingSymbol(segment.node()) == NO_SYMBOL;

            if (!segment.matchable())
            {
                representativeOf[classes] = index;
                classOf[index] = classes++;
                continue;
            }

            // interchangeable segments write the same text, so only classes with this text need comparing
            Integer written = classByText.get(segment.text());
            int first = written == null ? -1 : written;

            int match = -1;
            for (int candidate = first; candidate >= 0; candidate = nextClassOfSameText[candidate])
            {
                if (sameSegment(segments.get(representativeOf[candidate]), segment))
                {
                    match = candidate;
                    break;
                }
            }

            if (match < 0)
            {
                match = classes++;
                representativeOf[match] = index;
                nextClassOfSameText[match] = first;
                classByText.put(segment.text(), match);
            }
            classOf[index] = match;
        }
        return new RepeatIndex(classOf, nextOfEachClass(classOf, classes), textEnd, canStartGroup);
    }

    /** Returns the next segment of the same class as each segment, or {@code -1} where there is none. */
    private static int[] nextOfEachClass(int[] classOf, int classes)
    {
        int[] next = new int[classOf.length];
        int[] lastSeen = new int[classes];
        Arrays.fill(lastSeen, -1);

        for (int index = classOf.length - 1; index >= 0; index--)
        {
            next[index] = lastSeen[classOf[index]];
            lastSeen[classOf[index]] = index;
        }
        return next;
    }

    /**
     * Looks for the shortest repeating motif starting at a segment that pays for its brackets.
     *
     * @return the motif's length in segments, or zero if nothing worth collapsing starts here
     */
    private int repeatPeriod(RepeatIndex repeats, int from)
    {
        if (!repeats.canStartGroup(from))
        {
            return 0;
        }

        // the second turn opens with a segment interchangeable with this one, so no other period can repeat
        for (int next = repeats.nextOfSameClass(from); next >= 0; next = repeats.nextOfSameClass(next))
        {
            int period = next - from;
            // periods only grow, so once the chain is too short for two turns nothing later fits
            if (from + 2 * period > repeats.size())
            {
                return 0;
            }

            int count = repeats.repeatCount(from, period);
            if (count < minimumRepeat)
            {
                continue;
            }

            int motif = repeats.motifLength(from, period);
            // collapsing must earn its brackets, so CH2CH2 is left alone
            if (motif + 2 + String.valueOf(count).length() < motif * count)
            {
                return period;
            }
        }
        return 0;
    }

    /** Returns whether both segments write the same text, continuations aside. */
    private boolean sameSegment(Segment first, Segment second)
    {
        if (first.leading() != second.leading()
            || !rendersAlike(first.node(), second.node())
            || first.branches().size() != second.branches().size())
        {
            return false;
        }

        for (int i = 0; i < first.branches().size(); i++)
        {
            BranchRun ours = first.branches().get(i);
            BranchRun theirs = second.branches().get(i);
            if (ours.count() != theirs.count() || !interchangeable(ours.branch(), theirs.branch()))
            {
                return false;
            }
        }
        return true;
    }

    /** Returns whether both atoms write the same group, whatever hangs off them. */
    private boolean rendersAlike(Node first, Node second)
    {
        // ring markers are numbered one at a time, and an aromatic ring is delocalised, not repeating
        if (!first.ringBonds().isEmpty() || !second.ringBonds().isEmpty()
            || first.atom().aromatic() || second.atom().aromatic())
        {
            return false;
        }

        // comparing symbols rather than orders matches bonds that are both unwritten
        return first.atom().element().equals(second.atom().element())
            && first.atom().charge() == second.atom().charge()
            && first.atom().isotope().equals(second.atom().isotope())
            && molecule.totalHydrogenCount(first.atom()) == molecule.totalHydrogenCount(second.atom())
            && first.atom().hydrogenIsotopes().equals(second.atom().hydrogenIsotopes())
            && arrivingSymbol(first) == arrivingSymbol(second);
    }

    /** Returns whether both subtrees write the same text, so one can stand for the other. */
    private boolean interchangeable(Node first, Node second)
    {
        if (!first.matchable() || !second.matchable()
            || !rendersAlike(first, second) || first.children().size() != second.children().size())
        {
            return false;
        }

        for (int i = 0; i < first.children().size(); i++)
        {
            if (!interchangeable(first.children().get(i), second.children().get(i)))
            {
                return false;
            }
        }
        return true;
    }

    /** Returns the symbol of the bond the node was reached by, or {@link #NO_SYMBOL} if none is written. */
    private char arrivingSymbol(Node node)
    {
        return node.arrivingBond() == null ? NO_SYMBOL : bondSymbol(node.arrivingBond());
    }

    /** Appends a bond's symbol unless it is {@link #NO_SYMBOL}. */
    private static void appendBondSymbol(StringBuilder text, char symbol)
    {
        if (symbol != NO_SYMBOL)
        {
            text.append(symbol);
        }
    }

    /** Returns the count as it follows a repeat group. */
    private String countText(int count)
    {
        return unicode ? Unicode.subscript(count) : String.valueOf(count);
    }

    /**
     * An atom and everything reached through it.
     *
     * @param arrivingBond the bond traversed to reach it, or {@code null} for a root atom
     * @param ringBonds the ring-closure bonds to write markers for at this atom
     * @param children the subtrees hanging off it, in traced order
     * @param matchable whether this subtree can stand for an identical one, which a ring marker or aromatic atom within it rules out
     */
    private record Node(Atom atom, Bond arrivingBond, List<Bond> ringBonds, List<Node> children, boolean matchable)
    {
    }

    /**
     * A chain's segments with what repeat detection needs to know about each position.
     *
     * @param classOf each segment's class, shared exactly when segments are interchangeable
     * @param nextOfSameClass the next segment of the same class, or {@code -1} where there is none
     * @param textEnd the combined text length of the segments before each position, one entry longer than the chain
     * @param canStartGroup whether a repeat group may open at each segment
     */
    private record RepeatIndex(int[] classOf, int[] nextOfSameClass, int[] textEnd, boolean[] canStartGroup)
    {
        int size()
        {
            return classOf.length;
        }

        boolean canStartGroup(int segment)
        {
            return canStartGroup[segment];
        }

        /** Returns the next segment interchangeable with this one, or {@code -1} if there is none. */
        int nextOfSameClass(int segment)
        {
            return nextOfSameClass[segment];
        }

        /** Returns the combined text length of the motif. */
        int motifLength(int from, int period)
        {
            return textEnd[from + period] - textEnd[from];
        }

        /** Returns how many times the motif repeats from {@code from}, at least one. */
        int repeatCount(int from, int period)
        {
            int count = 1;
            while (from + (count + 1) * period <= size())
            {
                int next = from + count * period;
                boolean matches = true;
                for (int i = 0; i < period && matches; i++)
                {
                    matches = classOf[from + i] == classOf[next + i];
                }

                if (!matches)
                {
                    break;
                }
                count++;
            }
            return count;
        }
    }

    /** An atom of a depth-first traversal, with the bonds left to follow and the subtrees traced so far. */
    private static final class Visit
    {
        private final Atom atom;
        private final Bond arrivingBond;
        private final List<Bond> bonds;
        private List<Node> children;
        private int next;

        private Visit(Atom atom, Bond arrivingBond, List<Bond> bonds)
        {
            this.atom = atom;
            this.arrivingBond = arrivingBond;
            this.bonds = bonds;
        }

        private Atom atom()
        {
            return atom;
        }

        private Bond arrivingBond()
        {
            return arrivingBond;
        }

        private List<Node> children()
        {
            return children == null ? List.of() : children;
        }

        private void addChild(Node child)
        {
            if (children == null)
            {
                children = new ArrayList<>();
            }
            children.add(child);
        }

        /** Returns the next bond to follow, or {@code null} once all are followed. */
        private Bond nextBond()
        {
            return next < bonds.size() ? bonds.get(next++) : null;
        }
    }

    /**
     * A run of interchangeable branches at one atom, written once with a count.
     *
     * @param count how many of it there are, at least one
     */
    private record BranchRun(Node branch, int count)
    {
    }

    /**
     * One position along a chain.
     *
     * @param branches the branches hanging off it, the chain's continuation removed
     * @param leading whether nothing is written before it within its fragment
     * @param matchable whether this position can stand for an interchangeable one, which a ring marker or aromatic atom at it or in its branches rules out
     */
    private record Segment(Node node, List<BranchRun> branches, boolean leading, boolean matchable, String text)
    {
    }

    /**
     * Writes an atom as a group: element symbol, hydrogen count and charge, e.g. {@code CH3}, {@code NH4+} or a leading {@code H2O}.
     *
     * @param leading whether nothing is written before {@code atom} within its fragment, letting its hydrogens come first
     */
    private String groupOf(Atom atom, boolean leading)
    {
        StringBuilder group = new StringBuilder();
        String symbol = Nuclide.render(Nuclide.symbolOf(atom.element(), atom.isotope().orElse(0)), unicode, isotopeStyle);

        if (leading && hydrogensComeFirst(atom.element()))
        {
            appendHydrogens(group, atom);
            group.append(symbol);
        }
        else
        {
            group.append(symbol);
            appendHydrogens(group, atom);
        }

        int charge = atom.charge();
        if (charge != 0)
        {
            // written as 2- rather than -2
            int magnitude = Math.abs(charge);
            if (magnitude > 1)
            {
                group.append(unicode ? Unicode.superscript(magnitude) : String.valueOf(magnitude));
            }
            if (unicode)
            {
                group.append(charge > 0 ? Unicode.PLUS : Unicode.MINUS);
            }
            else
            {
                group.append(charge > 0 ? '+' : '-');
            }
        }
        return group.toString();
    }

    private boolean hydrogensComeFirst(String element)
    {
        // a wildcard stands for no element, so there is no ordering to apply
        if (element.equals(WILDCARD))
        {
            return false;
        }
        if (elementOrder == ElementOrder.HILL)
        {
            // Hill puts carbon above hydrogen and leaves the rest alphabetical
            return !element.equals("C") && "H".compareTo(element) < 0;
        }
        return Elements.iupacOrderOf("H") < Elements.iupacOrderOf(element);
    }

    /** Appends a group's hydrogens as {@code H} and a number above one, labelled ones as their own nuclide, e.g. {@code CH2D}. */
    private void appendHydrogens(StringBuilder group, Atom atom)
    {
        // ascending by mass number, so unlabelled hydrogens come before heavier ones
        molecule.hydrogenIsotopeCounts(atom).forEach((massNumber, count) ->
        {
            group.append(Nuclide.render(Nuclide.symbolOf("H", massNumber), unicode, isotopeStyle));
            if (count > 1)
            {
                group.append(unicode ? Unicode.subscript(count) : String.valueOf(count));
            }
        });
    }

    /** Returns the bond's symbol, or {@link #NO_SYMBOL} if none is rendered. */
    private char bondSymbol(Bond bond)
    {
        // a single bond is the default between groups, and an aromatic one has no order to mark
        if (!renderBondSymbols || bond.order() == BondOrder.SINGLE || bond.order() == BondOrder.AROMATIC)
        {
            return NO_SYMBOL;
        }
        return bond.order().symbol();
    }
}
