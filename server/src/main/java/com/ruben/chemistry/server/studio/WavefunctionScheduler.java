package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.basis.BasisLibrary;
import com.ruben.chemistry.quantum.field.AtomicDensity;
import com.ruben.chemistry.quantum.field.ElectronFields;
import com.ruben.chemistry.quantum.field.ElfBasins;
import com.ruben.chemistry.quantum.field.FieldGrid;
import com.ruben.chemistry.quantum.field.MolecularOrbitals;
import com.ruben.chemistry.quantum.field.NonCovalent;
import com.ruben.chemistry.quantum.field.OrbitalComposition;
import com.ruben.chemistry.quantum.field.OrbitalField;
import com.ruben.chemistry.quantum.population.RhfMullikenCharges;
import com.ruben.chemistry.quantum.population.RohfMullikenCharges;
import com.ruben.chemistry.quantum.population.UhfMullikenCharges;
import com.ruben.chemistry.quantum.scf.ScfListener;
import com.ruben.chemistry.quantum.scf.ScfSettings;
import com.ruben.chemistry.space.ElementData;
import com.ruben.chemistry.space.Structure3D;
import com.ruben.chemistry.space.Vec3;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Runs and caches Hartree-Fock calculations per session and molecule, and schedules the fields derived from them.
 */
public final class WavefunctionScheduler implements AutoCloseable
{
    /** How long a session must be left alone before its orbitals are calculated. */
    public static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(300);

    /** How far beyond the atoms the grid reaches, in ångström, which is far enough for an orbital to have faded away. */
    public static final double MARGIN = 4.0;

    /** The most points along the longest side of the grid, which keeps the field small enough to send. */
    public static final int LONGEST_SIDE = 48;

    /** The least spacing of the grid, in ångström. */
    public static final double FINEST = 0.2;

    /** The least density, in electrons per cubic bohr, at which the electrostatic potential is found, which is below any surface worth drawing. */
    public static final double POTENTIAL_FROM = 0.0005;

    /** The spin density, in electrons per cubic bohr, below which a calculation is taken to have none anywhere. */
    public static final double NO_SPIN = 1.0e-6;

    /** How many points a slice plane has along its longer side at most, which keeps the work of a plane a fraction of that of a grid. */
    public static final int PLANE_POINTS = 100;

    /** Margin in ångström of the finer contact grid (NCI, Laplacian, ELF); contacts lie between atoms, not in the tails. */
    public static final double CONTACT_MARGIN = 2.5;

    /** Most points along the longest side of the contact grid; finer because the gradient dips sharply at a contact. */
    public static final int CONTACT_LONGEST_SIDE = 80;

    /** Least spacing of the contact grid, in ångström. */
    public static final double CONTACT_FINEST = 0.1;

    /** Density in e/bohr³ below which ELF is left at zero, as it is noise in the tails. */
    public static final double LOCALISATION_FROM = 1.0e-6;

    /** Least ELF at a maximum for it to count as a basin. */
    public static final double BASIN_LEAST = 0.5;

    /** Fewest electrons a basin must hold; tail maxima hold next to nothing. */
    public static final double BASIN_SMALLEST = 0.1;

    /** How far an ELF maximum must rise above the pass to a higher one to be its own basin; smaller ripples are merged. */
    public static final double BASIN_PERSISTENCE = 0.02;

    /** The least spacing of a slice plane's points, in ångström. */
    public static final double PLANE_FINEST = 0.1;

    /** The greatest density at which it is found, which is above any surface worth drawing. */
    public static final double POTENTIAL_TO = 0.03;

    /** The kind of calculation that is closed-shell where the electrons pair up and unrestricted where they do not. */
    public static final String AUTOMATIC = ChargeModels.MULLIKEN;

    /** The kinds of calculation a client can ask for. */
    public static final List<String> MODELS = List.of(AUTOMATIC, ChargeModels.RHF, ChargeModels.UHF, ChargeModels.ROHF);

    /**
     * Makes a Hartree-Fock calculation, which tests replace with something they can count.
     */
    @FunctionalInterface
    public interface Wavefunctions
    {
        /**
         * @param model the kind of calculation: one of {@link #MODELS} other than {@link #AUTOMATIC}
         * @param structure the molecule, with positions in ångström
         * @param multiplicity the spin multiplicity, or {@code null} for the lowest the electron count allows
         * @param listener told how it is getting on, and able to stop it
         * @return the orbitals
         * @throws IllegalArgumentException if the kind of calculation cannot be made of this molecule, or not at this multiplicity
         */
        MolecularOrbitals calculate(String model, Structure3D structure, Integer multiplicity, ScfListener listener);
    }

    /**
     * One orbital to evaluate.
     *
     * @param fragment an atom of the molecule it is of, or {@code null} for the whole session calculated as one
     * @param spin which set of orbitals: {@code restricted}, {@code alpha} or {@code beta}
     * @param orbital which orbital of that set, counting from the lowest in energy at zero
     */
    public record Target(String fragment, String spin, int orbital)
    {
    }

    /** A calculation, and the version of the session it is of. */
    private record Cached(long version, MolecularOrbitals orbitals, String model, Structure3D structure, List<String> atoms)
    {
    }

    private final JobScheduler<OrbitalReport> levels;
    private final JobScheduler<List<FieldReport>> fields;
    private final JobScheduler<InteractionReport> interactions;
    private final JobScheduler<EspReport> potentials;
    private final JobScheduler<NciReport> contacts;
    private final JobScheduler<BasinReport> partitions;
    private final Map<String, JobScheduler<ScalarFieldReport>> scalars = new LinkedHashMap<>();
    private final JobScheduler<PlaneReport> planes;
    private final Wavefunctions wavefunctions;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Object lock = new Object();
    private volatile BiConsumer<StudioSession, CalculationReport> onCalculation = (session, report) ->
    {
    };

    /**
     * Calculates with Hartree-Fock in the basis the studio assigns its charges with.
     *
     * @param debounce how long a session must be left alone before its orbitals are calculated
     */
    public WavefunctionScheduler(Duration debounce)
    {
        this(debounce, WavefunctionScheduler::hartreeFock);
    }

    /**
     * @param debounce how long a session must be left alone before its orbitals are calculated
     * @param wavefunctions makes the calculations
     */
    public WavefunctionScheduler(Duration debounce, Wavefunctions wavefunctions)
    {
        this.levels = new JobScheduler<>(debounce);
        this.fields = new JobScheduler<>(debounce);
        this.interactions = new JobScheduler<>(debounce);
        this.potentials = new JobScheduler<>(debounce);
        this.contacts = new JobScheduler<>(debounce);
        this.partitions = new JobScheduler<>(debounce);
        for (String field : SCALAR_FIELDS)
        {
            scalars.put(field, new JobScheduler<>(debounce));
        }
        this.planes = new JobScheduler<>(debounce);
        this.wavefunctions = Objects.requireNonNull(wavefunctions, "wavefunctions");
    }

    /**
     * @param requested the kind of calculation a client asked for, if it did
     * @return the one of {@link #MODELS} to use, which is the automatic choice for one that is absent or not an orbital model
     */
    public static String resolve(String requested)
    {
        return requested != null && MODELS.contains(requested) ? requested : AUTOMATIC;
    }

    /**
     * Asks for the orbital energies, once the session has been left alone, replacing any such request for it that is waiting.
     *
     * @param session the session
     * @param requested the kind of calculation, as {@link #resolve} reads it
     * @param fragments the molecules to calculate each on its own, as an atom of each; empty or {@code null} for the whole session as one
     * @param deliver told the result, from another thread, only if it is not out of date
     */
    public void levels(StudioSession session, String requested, List<String> fragments, Map<String, Integer> spins, Consumer<OrbitalReport> deliver)
    {
        String model = resolve(requested);
        List<String> asked = fragments == null ? List.of() : List.copyOf(fragments);
        levels.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        List<OrbitalReport.Piece> pieces = new ArrayList<>();
                        // an empty list is the whole session, which is one calculation with no molecule named
                        for (String fragment : asked.isEmpty() ? Collections.<String>singletonList(null) : asked)
                        {
                            Cached made = calculation(session, described, model, fragment, spinOf(spins, fragment), run);
                            pieces.add(new OrbitalReport.Piece(fragment, made.model(), made.orbitals(), made.atoms(), positionsOf(made.structure())));
                        }
                        return OrbitalReport.of(session, described, model, asked, pieces).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return OrbitalReport.unavailable(session, described.version(), model, asked, unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> OrbitalReport.failed(session, described.version(), model, asked, elapsedMs, message),
                deliver);
    }

    /**
     * Asks for the values of some orbitals on grids round the molecules they are of, once the session has been left alone,
     * replacing any such request for it that is waiting.
     *
     * @param session the session
     * @param requested the kind of calculation, as {@link #resolve} reads it
     * @param targets the orbitals to evaluate
     * @param deliver told the results, one for each target in order, from another thread, only if they are not out of date
     */
    public void orbitals(StudioSession session, String requested, List<Target> targets, Map<String, Integer> spins, Consumer<List<FieldReport>> deliver)
    {
        String model = resolve(requested);
        List<Target> asked = List.copyOf(targets);
        fields.schedule(session,
                (described, run) ->
                {
                    List<FieldReport> reports = new ArrayList<>();
                    for (Target target : asked)
                    {
                        reports.add(field(session, described, model, target, spinOf(spins, target.fragment()), run));
                    }
                    return List.copyOf(reports);
                },
                (described, elapsedMs, message) -> asked.stream()
                        .map(target -> FieldReport.failed(session, described.version(), target.orbital(), target.spin(), target.fragment(), elapsedMs, message))
                        .toList(),
                deliver);
    }

    /**
     * Asks for how the orbitals of everything together are made of the orbitals of the molecules on their own, once the session
     * has been left alone, replacing any such request for it that is waiting.
     *
     * @param session the session
     * @param requested the kind of calculation, as {@link #resolve} reads it
     * @param deliver told the result, from another thread, only if it is not out of date
     */
    public void interaction(StudioSession session, String requested, Map<String, Integer> spins, Consumer<InteractionReport> deliver)
    {
        String model = resolve(requested);
        interactions.schedule(session,
                (described, run) ->
                {
                    List<List<Integer>> parts = ForceReport.connectedParts(described.structure());
                    if (parts.size() < 2)
                    {
                        return InteractionReport.unavailable(session, described.version(), model, "An interaction diagram needs at least two molecules, and this session has only one");
                    }

                    try
                    {
                        Cached whole = calculation(session, described, model, null, spinOf(spins, null), run);
                        List<Cached> molecules = new ArrayList<>();
                        for (List<Integer> part : parts)
                        {
                            String molecule = described.sites().get(part.getFirst());
                            molecules.add(calculation(session, described, model, molecule, spinOf(spins, molecule), run));
                        }

                        List<InteractionReport.Link> links = new ArrayList<>();
                        for (int m = 0; m < parts.size(); m++)
                        {
                            links.addAll(links(whole, molecules.get(m), described.sites().get(parts.get(m).getFirst()), parts.get(m)));
                            run.check();
                        }
                        return InteractionReport.of(session, described, model, whole.orbitals(), whole.model(), molecules.stream().map(Cached::orbitals).toList(),
                                molecules.stream().map(Cached::model).toList(), parts.stream().map(part -> described.sites().get(part.getFirst())).toList(), links).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return InteractionReport.unavailable(session, described.version(), model, unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> InteractionReport.failed(session, described.version(), model, elapsedMs, message),
                deliver);
    }

    /**
     * @param whole the calculation of everything together
     * @param molecule the calculation of one molecule on its own
     * @param fragment an atom of the molecule
     * @param sites the sites of the molecule among the whole's, in site order
     * @return how much of each orbital of the whole is each orbital of the molecule, of the sets that have the same spin
     */
    private static List<InteractionReport.Link> links(Cached whole, Cached molecule, String fragment, List<Integer> sites)
    {
        // the molecule's basis functions are the whole's at its sites, in the same order
        List<Integer> functions = new ArrayList<>();
        for (int function = 0; function < whole.orbitals().basis().size(); function++)
        {
            if (sites.contains(whole.orbitals().basis().siteOfFunction().get(function)))
            {
                functions.add(function);
            }
        }

        List<InteractionReport.Link> links = new ArrayList<>();
        for (MolecularOrbitals.Channel together : whole.orbitals().channels())
        {
            MolecularOrbitals.Channel alone = molecule.orbitals().channel(together.spin());
            if (alone == null)
            {
                continue;
            }

            double[][] overlaps = OrbitalComposition.overlaps(whole.orbitals(), together, functions, molecule.orbitals(), alone);
            for (int k = 0; k < overlaps.length; k++)
            {
                for (int j = 0; j < overlaps[k].length; j++)
                {
                    double weight = overlaps[k][j] * overlaps[k][j];
                    if (weight >= InteractionReport.LEAST_WEIGHT)
                    {
                        links.add(new InteractionReport.Link(together.spin(), k, fragment, j, Math.round(weight * 1.0e4) / 1.0e4));
                    }
                }
            }
        }
        return links;
    }

    /**
     * Asks for the electron density of the session, or of one of its molecules, with its electrostatic potential beside it, on a grid round the
     * atoms, once the session has been left alone, replacing any such request for it that is waiting. The potential is found only where the
     * density is near enough to the surfaces it can be drawn on to be of use.
     *
     * @param session the session
     * @param requested the kind of calculation, as {@link #resolve} reads it
     * @param fragment an atom of the molecule to calculate, or {@code null} for the whole session
     * @param deliver told the result, from another thread, only if it is not out of date
     */
    public void potential(StudioSession session, String requested, String fragment, Integer multiplicity, Consumer<EspReport> deliver)
    {
        String model = resolve(requested);
        potentials.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        Cached made = calculation(session, described, model, fragment, multiplicity, run);
                        FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), MARGIN, LONGEST_SIDE, FINEST);
                        float[] density = ElectronFields.evaluate(made.orbitals(), grid, run::check);
                        float[] potential = ElectronFields.potential(made.orbitals(), grid, density, POTENTIAL_FROM, POTENTIAL_TO, run::check);
                        return EspReport.of(session, described.version(), fragment, grid, density, potential).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return EspReport.failed(session, described.version(), fragment, run.elapsedMs(), unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> EspReport.failed(session, described.version(), fragment, elapsedMs, message),
                deliver);
    }

    /**
     * Schedules the non-covalent interaction fields (reduced density gradient and signed density), replacing any waiting request.
     */
    public void contacts(StudioSession session, String requested, String fragment, Integer multiplicity, Consumer<NciReport> deliver)
    {
        String model = resolve(requested);
        contacts.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        Cached made = calculation(session, described, model, fragment, multiplicity, run);
                        FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), CONTACT_MARGIN, CONTACT_LONGEST_SIDE, CONTACT_FINEST);
                        return NciReport.of(session, described.version(), fragment, grid, NonCovalent.evaluate(made.orbitals(), grid, run::check)).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return NciReport.failed(session, described.version(), fragment, run.elapsedMs(), unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> NciReport.failed(session, described.version(), fragment, elapsedMs, message),
                deliver);
    }

    /**
     * Schedules the ELF and its basins, replacing any waiting request.
     */
    public void basins(StudioSession session, String requested, String fragment, Integer multiplicity, Consumer<BasinReport> deliver)
    {
        String model = resolve(requested);
        partitions.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        Cached made = calculation(session, described, model, fragment, multiplicity, run);
                        List<Vec3> centres = positionsOf(made.structure());
                        List<Double> radii = made.structure().sites().stream().map(site -> ElementData.covalentRadius(ElementData.numberOf(site.element()))).toList();
                        FieldGrid grid = FieldGrid.around(centres, CONTACT_MARGIN, CONTACT_LONGEST_SIDE, CONTACT_FINEST);
                        float[] elf = ElectronFields.localisation(made.orbitals(), grid, LOCALISATION_FROM, run::check);
                        float[] density = ElectronFields.evaluate(made.orbitals(), grid, run::check);
                        ElfBasins.Partition partition = ElfBasins.partition(elf, density, grid, centres, radii, BASIN_LEAST, BASIN_SMALLEST, BASIN_PERSISTENCE);
                        return BasinReport.of(session, described.version(), fragment, grid, elf, partition, made.atoms()).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return BasinReport.failed(session, described.version(), fragment, run.elapsedMs(), unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> BasinReport.failed(session, described.version(), fragment, elapsedMs, message),
                deliver);
    }

    /** The scalar fields available by name. */
    public static final List<String> SCALAR_FIELDS = List.of("density", "spin", "intermolecular", "deformation", "laplacian", "elf");

    /**
     * Schedules a scalar field, replacing any waiting request for the same field.
     *
     * @param field one of {@link #SCALAR_FIELDS}
     * @param fragment ignored for {@code intermolecular}, which is always of the whole session
     * @throws IllegalArgumentException if there is no such field
     */
    public void scalarField(StudioSession session, String field, String requested, String fragment, Integer multiplicity, Consumer<ScalarFieldReport> deliver)
    {
        JobScheduler<ScalarFieldReport> scheduler = scalars.get(field);
        if (scheduler == null)
        {
            throw new IllegalArgumentException("no field is called '" + field + "'; the fields are " + SCALAR_FIELDS);
        }

        // intermolecular spans the whole session
        String of = "intermolecular".equals(field) ? null : fragment;
        schedule(scheduler, field, session, resolve(requested), of, deliver, evaluation(field, session, of, multiplicity));
    }

    /** Free-atom densities by element, cached as they do not depend on the molecule. */
    private static final Map<String, AtomicDensity> FREE_ATOMS = new ConcurrentHashMap<>();

    /**
     * The free atom's density in the molecules' basis.
     *
     * @throws IllegalArgumentException if there is no reference atom for the element
     */
    private static AtomicDensity freeAtom(String element)
    {
        AtomicDensity held = FREE_ATOMS.get(element);
        if (held == null)
        {
            held = AtomicDensity.of(element, BasisLibrary.cep31g());
            FREE_ATOMS.put(element, held);
        }
        return held;
    }

    /** How to work out the given scalar field. */
    private Evaluation evaluation(String field, StudioSession session, String fragment, Integer multiplicity)
    {
        return switch (field)
        {
            case "density" -> (described, model, run) ->
            {
                Cached made = calculation(session, described, model, fragment, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), MARGIN, LONGEST_SIDE, FINEST);
                return new Evaluated(grid, ElectronFields.evaluate(made.orbitals(), grid, run::check));
            };
            case "spin" -> (described, model, run) ->
            {
                Cached made = calculation(session, described, model, fragment, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), MARGIN, LONGEST_SIDE, FINEST);
                float[] spin = ElectronFields.spin(made.orbitals(), grid, run::check);
                float greatest = 0.0f;
                for (float value : spin)
                {
                    greatest = Math.max(greatest, Math.abs(value));
                }
                if (greatest < NO_SPIN)
                {
                    throw new IllegalArgumentException("This " + (fragment == null ? "system" : "molecule") + " has no unpaired electrons, so its spin density is zero."
                            + " Try a radical, such as [CH3] or [O] (the oxygen atom)");
                }
                return new Evaluated(grid, spin);
            };
            case "intermolecular" -> (described, model, run) ->
            {
                List<List<Integer>> parts = ForceReport.connectedParts(described.structure());
                if (parts.size() < 2)
                {
                    throw new IllegalArgumentException("The interaction density needs two or more molecules in the session");
                }

                Cached whole = calculation(session, described, model, null, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(whole.structure()), MARGIN, LONGEST_SIDE, FINEST);
                float[] change = ElectronFields.evaluate(whole.orbitals(), grid, run::check);
                for (List<Integer> part : parts)
                {
                    Cached alone = calculation(session, described, model, described.sites().get(part.getFirst()), run);
                    float[] density = ElectronFields.evaluate(alone.orbitals(), grid, run::check);
                    for (int at = 0; at < change.length; at++)
                    {
                        change[at] -= density[at];
                    }
                }
                return new Evaluated(grid, change);
            };
            case "deformation" -> (described, model, run) ->
            {
                Cached made = calculation(session, described, model, fragment, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), CONTACT_MARGIN, CONTACT_LONGEST_SIDE, CONTACT_FINEST);
                List<AtomicDensity> atoms = made.structure().sites().stream().map(site -> freeAtom(site.element())).toList();
                return new Evaluated(grid, ElectronFields.deformation(made.orbitals(), positionsOf(made.structure()), atoms, grid, run::check));
            };
            case "laplacian" -> (described, model, run) ->
            {
                Cached made = calculation(session, described, model, fragment, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), CONTACT_MARGIN, CONTACT_LONGEST_SIDE, CONTACT_FINEST);
                return new Evaluated(grid, ElectronFields.negativeLaplacian(made.orbitals(), grid, run::check));
            };
            case "elf" -> (described, model, run) ->
            {
                Cached made = calculation(session, described, model, fragment, multiplicity, run);
                FieldGrid grid = FieldGrid.around(positionsOf(made.structure()), CONTACT_MARGIN, CONTACT_LONGEST_SIDE, CONTACT_FINEST);
                return new Evaluated(grid, ElectronFields.localisation(made.orbitals(), grid, LOCALISATION_FROM, run::check));
            };
            default -> throw new IllegalArgumentException("no field is called '" + field + "'");
        };
    }

    /**
     * Asks for the electrostatic potential on a flat grid across the molecule, once the session has been left alone, replacing any such
     * request for it that is waiting and abandoning one that is under way, so that sliding the plane asks for each place it stops at.
     * The plane spans the box the grids of the other fields are worked out in.
     *
     * @param session the session
     * @param requested the kind of calculation, as {@link #resolve} reads it
     * @param fragment an atom of the molecule to calculate, or {@code null} for the whole session
     * @param multiplicity the spin multiplicity to calculate it at, or {@code null} for the lowest the electron count allows
     * @param axis the axis the plane is at right angles to: {@code x}, {@code y} or {@code z}
     * @param position how far along the box in that axis the plane is, from 0 to 1, which is held to that range
     * @param deliver told the result, from another thread, only if it is not out of date
     */
    public void plane(StudioSession session, String requested, String fragment, Integer multiplicity, String axis, double position, Consumer<PlaneReport> deliver)
    {
        String model = resolve(requested);
        double held = Double.isFinite(position) ? Math.clamp(position, 0.0, 1.0) : 0.5;
        planes.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        // the plane's two axes are the other two, in the order that goes round: x then y, y then z, z then x
                        int normal = switch (axis == null ? "" : axis)
                        {
                            case "x" -> 0;
                            case "y" -> 1;
                            case "z" -> 2;
                            default -> throw new IllegalArgumentException("The plane's axis must be x, y or z, not '" + axis + "'");
                        };
                        int first = (normal + 1) % 3;
                        int second = (normal + 2) % 3;

                        Cached made = calculation(session, described, model, fragment, multiplicity, run);
                        FieldGrid box = FieldGrid.around(positionsOf(made.structure()), MARGIN, LONGEST_SIDE, FINEST);
                        double[] low = {box.origin().x(), box.origin().y(), box.origin().z()};
                        double[] extent = {(box.nx() - 1) * box.spacing(), (box.ny() - 1) * box.spacing(), (box.nz() - 1) * box.spacing()};

                        double step = Math.max(PLANE_FINEST, Math.max(extent[first], extent[second]) / (PLANE_POINTS - 1));
                        int width = (int) Math.round(extent[first] / step) + 1;
                        int height = (int) Math.round(extent[second] / step) + 1;

                        double[] corner = low.clone();
                        corner[normal] = low[normal] + held * extent[normal];
                        Vec3 origin = new Vec3(corner[0], corner[1], corner[2]);
                        Vec3 along = unit(first, extent[first] / (width - 1));
                        Vec3 up = unit(second, extent[second] / (height - 1));

                        float[] potential = ElectronFields.potentialOnPlane(made.orbitals(), origin, along, up, width, height, run::check);
                        return PlaneReport.of(session, described.version(), fragment, axis, held,
                                List.of(origin, shift(origin, along, width - 1), shift(shift(origin, along, width - 1), up, height - 1), shift(origin, up, height - 1)),
                                width, height, potential).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return PlaneReport.failed(session, described.version(), fragment, axis, held, run.elapsedMs(), unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> PlaneReport.failed(session, described.version(), fragment, axis, held, elapsedMs, message),
                deliver);
    }

    /**
     * @param axis 0, 1 or 2 for x, y or z
     * @param length how long
     * @return a vector of that length along the axis
     */
    private static Vec3 unit(int axis, double length)
    {
        return new Vec3(axis == 0 ? length : 0.0, axis == 1 ? length : 0.0, axis == 2 ? length : 0.0);
    }

    /**
     * @param from a point
     * @param step a step
     * @param times how many steps to take
     * @return the point that far on
     */
    private static Vec3 shift(Vec3 from, Vec3 step, int times)
    {
        return new Vec3(from.x() + times * step.x(), from.y() + times * step.y(), from.z() + times * step.z());
    }

    /** Some density on a grid. */
    private record Evaluated(FieldGrid grid, float[] values)
    {
    }

    /** Works out a density, from calculations that it asks for. */
    @FunctionalInterface
    private interface Evaluation
    {
        /**
         * @param described the geometry
         * @param model the kind of calculation, already resolved
         * @param run lets the work be stopped when it is out of date
         * @return the density, on the grid it was worked out on
         * @throws IllegalArgumentException if there is no such density to be had
         */
        Evaluated evaluate(StudioSession.Described described, String model, JobScheduler.Run run);
    }

    /**
     * Schedules a scalar field, reporting a failure with its reason.
     *
     * @param field one of {@link #SCALAR_FIELDS}
     * @param model already resolved
     */
    private void schedule(JobScheduler<ScalarFieldReport> scheduler, String field, StudioSession session, String model, String fragment, Consumer<ScalarFieldReport> deliver, Evaluation evaluation)
    {
        scheduler.schedule(session,
                (described, run) ->
                {
                    try
                    {
                        Evaluated made = evaluation.evaluate(described, model, run);
                        return ScalarFieldReport.of(field, session, described.version(), fragment, made.grid(), made.values()).elapsed(run.elapsedMs());
                    }
                    catch (IllegalArgumentException unsuitable)
                    {
                        return ScalarFieldReport.failed(field, session, described.version(), fragment, run.elapsedMs(), unsuitable.getMessage());
                    }
                },
                (described, elapsedMs, message) -> ScalarFieldReport.failed(field, session, described.version(), fragment, elapsedMs, message),
                deliver);
    }

    /** Stops calculating anything, and abandons what is waiting. */
    @Override
    public void close()
    {
        levels.close();
        fields.close();
        interactions.close();
        potentials.close();
        contacts.close();
        partitions.close();
        scalars.values().forEach(JobScheduler::close);
        planes.close();
    }

    /**
     * @param session the session
     * @param described the geometry
     * @param model the kind of calculation, already resolved
     * @param target the orbital to evaluate
     * @param run lets the work be stopped when it is out of date
     * @return the orbital's values on a grid, or a failure that says why it cannot be
     */
    private FieldReport field(StudioSession session, StudioSession.Described described, String model, Target target, Integer multiplicity, JobScheduler.Run run)
    {
        Cached made = calculation(session, described, model, target.fragment(), multiplicity, run);
        MolecularOrbitals.Channel channel = made.orbitals().channel(target.spin());
        if (channel == null)
        {
            return FieldReport.failed(session, described.version(), target.orbital(), target.spin(), target.fragment(), run.elapsedMs(),
                    "This calculation has no " + target.spin() + " orbitals; it has " + made.orbitals().channels().stream().map(MolecularOrbitals.Channel::spin).toList());
        }
        if (target.orbital() < 0 || target.orbital() >= channel.energies().length)
        {
            return FieldReport.failed(session, described.version(), target.orbital(), target.spin(), target.fragment(), run.elapsedMs(),
                    "There is no orbital " + target.orbital() + "; there are " + channel.energies().length);
        }

        List<Vec3> positions = made.structure().conformers().getFirst().positions();
        FieldGrid grid = FieldGrid.around(positions, MARGIN, LONGEST_SIDE, FINEST);
        float[] values = OrbitalField.evaluate(made.orbitals().basis(), channel.coefficients().column(target.orbital()), grid, run::check);
        return FieldReport.of(session, described.version(), target.orbital(), target.spin(), target.fragment(), grid, values).elapsed(run.elapsedMs());
    }

    /**
     * @param session the session
     * @param described the geometry
     * @param model the kind of calculation, already resolved
     * @param fragment an atom of the molecule to calculate, or {@code null} for the whole session
     * @param run lets the calculation be stopped when it is out of date
     * @return the calculation of that geometry, which is the one kept if it is of the same version
     * @throws IllegalArgumentException if no molecule has the atom
     */
    private Cached calculation(StudioSession session, StudioSession.Described described, String model, String fragment, JobScheduler.Run run)
    {
        return calculation(session, described, model, fragment, null, run);
    }

    /**
     * @param session the session
     * @param described the geometry
     * @param model the kind of calculation, already resolved
     * @param fragment an atom of the molecule to calculate, or {@code null} for the whole session
     * @param multiplicity the spin multiplicity, or {@code null} for the lowest the electron count allows
     * @param run lets the calculation be stopped when it is out of date
     * @return the calculation of that geometry, which is the one kept if it is of the same version
     * @throws IllegalArgumentException if no molecule has the atom, or the electrons cannot have the multiplicity
     */
    private Cached calculation(StudioSession session, StudioSession.Described described, String model, String fragment, Integer multiplicity, JobScheduler.Run run)
    {
        // one calculation at a time, so that a request for the levels and one for an orbital do not both run it
        synchronized (lock)
        {
            String key = session.sessionId() + "|" + model + "|" + (multiplicity == null ? "" : multiplicity) + "|" + (fragment == null ? "" : fragment);
            Cached held = cache.get(key);
            if (held != null && held.version() == described.version())
            {
                return held;
            }

            List<Integer> part = fragment == null ? null : partOf(described, fragment);
            Structure3D structure = part == null ? described.structure() : ForceReport.alone(described.structure(), part);
            List<String> atoms = part == null ? described.sites() : part.stream().map(described.sites()::get).toList();
            long started = System.nanoTime();
            MolecularOrbitals made = wavefunctions.calculate(model, structure, multiplicity, new ScfListener()
            {
                @Override
                public void stage(String stage)
                {
                    run.check();
                }

                @Override
                public void iteration(int iteration, double energy, double error)
                {
                    run.check();
                }
            });
            Cached fresh = new Cached(described.version(), made, kind(model, made), structure, atoms);
            cache.put(key, fresh);
            onCalculation.accept(session, CalculationReport.of(session, described.version(), fragment, fresh.model(), multiplicityOf(made), electronsIn(made), made.iterations(),
                    made.totalEnergy(), (System.nanoTime() - started) / 1_000_000));
            return fresh;
        }
    }

    /**
     * @param structure a molecule
     * @return where each of its sites is, in site order, in ångström
     */
    private static List<Vec3> positionsOf(Structure3D structure)
    {
        List<Vec3> positions = structure.conformers().getFirst().positions();
        return structure.sites().stream().map(site -> positions.get(site.index())).toList();
    }

    /**
     * Sets a listener called on the calculating thread for each newly made, not cached, calculation.
     */
    public void onCalculation(BiConsumer<StudioSession, CalculationReport> listener)
    {
        this.onCalculation = Objects.requireNonNull(listener, "listener");
    }

    /**
     * Drops a session's cached calculations and returns how many there were.
     */
    public int forget(StudioSession session)
    {
        synchronized (lock)
        {
            String prefix = session.sessionId() + "|";
            int before = cache.size();
            cache.keySet().removeIf(key -> key.startsWith(prefix));
            return before - cache.size();
        }
    }

    /** The multiplicity requested for the molecule ({@code spins} keys the whole session by the empty string), or {@code null} for the lowest possible. */
    private static Integer spinOf(Map<String, Integer> spins, String fragment)
    {
        return spins == null ? null : spins.get(fragment == null ? "" : fragment);
    }

    /** The spin multiplicity of the calculation: unpaired electrons plus one. */
    static int multiplicityOf(MolecularOrbitals orbitals)
    {
        if (orbitals.channels().size() == 2)
        {
            return Math.abs(Arrays.stream(orbitals.channels().get(0).occupancy()).sum() - Arrays.stream(orbitals.channels().get(1).occupancy()).sum()) + 1;
        }
        return (int) Arrays.stream(orbitals.channels().getFirst().occupancy()).filter(occupancy -> occupancy == 1).count() + 1;
    }

    /** The number of electrons in the calculation. */
    static int electronsIn(MolecularOrbitals orbitals)
    {
        return orbitals.channels().stream().mapToInt(channel -> Arrays.stream(channel.occupancy()).sum()).sum();
    }

    /**
     * Explicitly treated electron counts for a session and each of its molecules.
     *
     * @param molecules one entry per molecule
     */
    public record Electrons(int total, List<Part> molecules)
    {
        /** A molecule, identified by one of its atoms, and its electron count. */
        public record Part(String atom, int electrons)
        {
        }
    }

    /** The electron counts of the session and each of its molecules. */
    public static Electrons electrons(StudioSession session)
    {
        StudioSession.Described described = session.describe();
        BasisLibrary library = BasisLibrary.cep31g();
        List<Electrons.Part> parts = new ArrayList<>();
        for (List<Integer> part : ForceReport.connectedParts(described.structure()))
        {
            parts.add(new Electrons.Part(described.sites().get(part.getFirst()), ChargeModels.electrons(ForceReport.alone(described.structure(), part), library)));
        }
        return new Electrons(ChargeModels.electrons(described.structure(), library), List.copyOf(parts));
    }

    /**
     * @param described the whole session's geometry
     * @param atom an atom of one of its molecules
     * @return the sites of that molecule, in site order
     * @throws IllegalArgumentException if no molecule has the atom
     */
    private static List<Integer> partOf(StudioSession.Described described, String atom)
    {
        for (List<Integer> part : ForceReport.connectedParts(described.structure()))
        {
            if (part.stream().anyMatch(site -> described.sites().get(site).equals(atom)))
            {
                return part;
            }
        }
        throw new IllegalArgumentException("No molecule has the atom " + atom);
    }

    /**
     * @param model the kind of calculation that was asked for, already resolved
     * @param orbitals the orbitals of the calculation
     * @return the name of the kind of calculation it was, which the automatic choice gives away by whether it made two sets of orbitals
     */
    private static String kind(String model, MolecularOrbitals orbitals)
    {
        if (!AUTOMATIC.equals(model))
        {
            return model;
        }
        return orbitals.channels().size() == 2 ? ChargeModels.UHF : ChargeModels.RHF;
    }

    /**
     * Makes the calculation the studio assigns its charges with, with the lowest spin the electron count allows.
     *
     * @param model the kind of calculation, with {@link #AUTOMATIC} meaning closed-shell where the electrons pair up
     * @param structure the molecule
     * @param requested the spin multiplicity, or {@code null} for the lowest the electron count allows
     * @param listener told how it is getting on
     * @return the orbitals
     * @throws IllegalArgumentException if the electrons cannot have the multiplicity, or the kind of calculation cannot have it
     */
    private static MolecularOrbitals hartreeFock(String model, Structure3D structure, Integer requested, ScfListener listener)
    {
        BasisLibrary library = BasisLibrary.cep31g();
        ScfSettings settings = ScfSettings.defaults().withListener(listener);
        int electrons = ChargeModels.electrons(structure, library);
        int multiplicity = ChargeModels.multiplicityFor(electrons, requested);
        if (ChargeModels.RHF.equals(model) && multiplicity != 1)
        {
            throw new IllegalArgumentException("Closed-shell restricted Hartree-Fock can only be a singlet; choose unrestricted or restricted open-shell for a multiplicity of " + multiplicity);
        }
        return switch (model)
        {
            case ChargeModels.RHF -> MolecularOrbitals.of(new RhfMullikenCharges(library, settings).run(structure, 0));
            case ChargeModels.UHF -> MolecularOrbitals.of(new UhfMullikenCharges(library, multiplicity, settings).run(structure, 0));
            case ChargeModels.ROHF -> MolecularOrbitals.of(new RohfMullikenCharges(library, multiplicity, settings).run(structure, 0));
            default -> multiplicity == 1
                    ? MolecularOrbitals.of(new RhfMullikenCharges(library, settings).run(structure, 0))
                    : MolecularOrbitals.of(new UhfMullikenCharges(library, multiplicity, settings).run(structure, 0));
        };
    }
}
