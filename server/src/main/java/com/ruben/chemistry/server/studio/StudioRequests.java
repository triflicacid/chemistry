package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.server.molecule.Camera;
import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Quaternion;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class StudioRequests
{
    private StudioRequests()
    {
    }

    /** @param conformers how many to embed if it has no shape yet (optional, default one) */
    public record OpenRequest(String moleculeId, Integer conformers)
    {
    }

    /** @param sinceVersion the version the client holds, reported so a gap is visible in the logs */
    public record ResyncRequest(String sessionId, Long sinceVersion)
    {
    }

    /**
     * @param baseVersion the version the client was looking at; a rebuild over a changed session is refused
     * @param smiles read as written
     */
    public record SubmitRequest(String sessionId, Long baseVersion, String smiles)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param commit whether this ends the edit it belongs to (optional, default true)
     * @param atoms each with only the fields that change
     */
    public record PatchRequest(String sessionId, Long baseVersion, Boolean commit, List<AtomPatch> atoms)
    {
    }

    /** @param position in ångström */
    public record AtomPatch(String id, Vec3 position)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param commit whether this ends the edit it belongs to (optional, default true)
     * @param position the molecule's origin in the scene, in ångström
     * @param rotation about the molecule's origin, as a quaternion
     */
    public record TransformRequest(String sessionId, Long baseVersion, Boolean commit, Vec3 position, Quaternion rotation)
    {
        public Pose pose()
        {
            return new Pose(position, rotation);
        }
    }

    /**
     * @param position in the scene, in ångström
     * @param target the point looked at, in ångström
     * @param fov vertical field of view, in degrees
     * @param roll about the viewing direction, in degrees
     */
    public record CameraRequest(String sessionId, Vec3 position, Vec3 target, Double fov, Double roll)
    {
        /** @throws IllegalArgumentException if any of it is missing or not a usable camera */
        public Camera camera()
        {
            if (fov == null || roll == null)
            {
                throw new IllegalArgumentException("position, target, fov and roll are required");
            }
            return new Camera(position, target, fov, roll);
        }
    }

    /** @param locked {@code true} to lock the atoms, {@code false} to unlock them */
    public record LockRequest(String sessionId, Long baseVersion, List<String> atoms, Boolean locked)
    {
    }

    /** @param baseVersion the version the client was looking at; an optimisation of a changed structure is refused */
    public record OptimiseRequest(String sessionId, Long baseVersion)
    {
    }

    /**
     * @param model the charge model name (optional; {@link ChargeModels#DEFAULT} if absent)
     * @param multiplicity spin multiplicity for the whole session; absent for the lowest the electron count allows
     */
    public record ChargesRequest(String sessionId, String model, Integer multiplicity)
    {
    }

    public record ForcesRequest(String sessionId)
    {
    }

    public record ScanRequest(String sessionId)
    {
    }

    /**
     * @param model {@code rhf}, {@code uhf} or {@code rohf}; {@code mulliken} or absent for the automatic choice (closed-shell where
     *     electrons pair up, otherwise unrestricted)
     * @param fragments the molecules to calculate each on its own, as an atom of each; absent or empty for the whole session as one
     * @param multiplicities spin multiplicity by an atom of each molecule, or by the empty string for the whole session; absent entries use the
     *     lowest the electron count allows
     */
    public record OrbitalsRequest(String sessionId, String model, List<String> fragments, Map<String, Integer> multiplicities)
    {
    }

    /**
     * @param model as for {@link OrbitalsRequest}
     * @param multiplicities as for {@link OrbitalsRequest}
     */
    public record InteractionRequest(String sessionId, String model, Map<String, Integer> multiplicities)
    {
    }

    /**
     * @param model as for {@link OrbitalsRequest}
     * @param fragment an atom of the molecule, or absent for the whole session
     * @param multiplicity absent for the lowest the electron count allows
     */
    public record GridRequest(String sessionId, String model, String fragment, Integer multiplicity)
    {
    }

    /**
     * @param model as for {@link OrbitalsRequest}
     * @param fragment an atom of the molecule, or absent for the whole session
     * @param multiplicity absent for the lowest the electron count allows
     * @param axis the axis the plane is perpendicular to: {@code x}, {@code y} or {@code z}
     * @param position 0 to 1 along the molecule's box in that axis
     */
    public record PlaneRequest(String sessionId, String model, String fragment, Integer multiplicity, String axis, Double position)
    {
    }

    /**
     * @param field one of {@link WavefunctionScheduler#SCALAR_FIELDS}
     * @param model as for {@link OrbitalsRequest}
     * @param fragment an atom of the molecule, or absent for the whole session
     * @param multiplicity absent for the lowest the electron count allows
     */
    public record ScalarFieldRequest(String sessionId, String field, String model, String fragment, Integer multiplicity)
    {
    }

    /**
     * One orbital to evaluate.
     *
     * @param fragment an atom of the molecule, or absent for the whole session as one
     * @param spin {@code restricted}, {@code alpha} or {@code beta}
     * @param orbital counting from the lowest in energy at zero
     */
    public record FieldTarget(String fragment, String spin, Integer orbital)
    {
    }

    /**
     * @param kind only {@code orbital} is supported
     * @param model as for {@link OrbitalsRequest}
     * @param targets each answered by a field
     * @param multiplicities as for {@link OrbitalsRequest}
     */
    public record FieldRequest(String sessionId, String kind, String model, List<FieldTarget> targets, Map<String, Integer> multiplicities)
    {
    }

    public record CancelOptimiseRequest(String sessionId)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param length in ångström
     * @param hold the bond atom to leave where it is (optional; none held if absent)
     * @param commit whether this ends the edit it belongs to (optional, default true)
     */
    public record BondLengthRequest(String sessionId, Long baseVersion, String bond, Double length, String hold, Boolean commit)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param from an atom bonded to the bond's first atom, which the torsion is measured from
     * @param to an atom bonded to the bond's second atom, which the torsion is measured to
     * @param angle in degrees
     * @param hold the bond atom whose side stays where it is (optional; none held if absent)
     * @param commit whether this ends the edit it belongs to (optional, default true)
     */
    public record BondTorsionRequest(String sessionId, Long baseVersion, String bond, String from, String to, Double angle, String hold, Boolean commit)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param centre the atom the angle is at
     * @param angle in degrees
     * @param hold {@code from} or {@code to}, whose side stays where it is (optional; none held if absent)
     * @param commit whether this ends the edit it belongs to (optional, default true)
     */
    public record AngleRequest(String sessionId, Long baseVersion, String centre, String from, String to, Double angle, String hold, Boolean commit)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param element new element symbol (optional; unchanged if absent)
     * @param charge new formal charge, 0 for none (optional; unchanged if absent)
     * @param isotope new mass number, 0 for natural abundance (optional; unchanged if absent)
     */
    public record AtomSetRequest(String sessionId, Long baseVersion, String atom, String element, Integer charge, Integer isotope)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param attach the atom to bond it to (optional; if absent {@code position} is required, if present without {@code position} the server places the atom)
     * @param order the bond to {@code attach} (optional, default single)
     * @param position in ångström in the molecule's own frame (optional with {@code attach}, required without)
     */
    public record AtomAddRequest(String sessionId, Long baseVersion, String element, String attach, BondOrder order, Vec3 position)
    {
    }

    /**
     * @param baseVersion the version the client was looking at when it composed the request
     * @param hydrogens whether to delete too each hydrogen bonded only to a deleted atom (optional, default false)
     */
    public record AtomDeleteRequest(String sessionId, Long baseVersion, List<String> atoms, Boolean hydrogens)
    {
    }

    /** @param atoms the atoms to give the hydrogens that fill their valence */
    public record AtomFillRequest(String sessionId, Long baseVersion, List<String> atoms)
    {
    }

    /** @param order (optional, default single) */
    public record BondAddRequest(String sessionId, Long baseVersion, String first, String second, BondOrder order)
    {
    }

    public record BondDeleteRequest(String sessionId, Long baseVersion, List<String> bonds)
    {
    }

    /**
     * @param bond (optional if {@code bonds} names them)
     * @param bonds all changed in one edit (optional if {@code bond} names one)
     */
    public record BondOrderRequest(String sessionId, Long baseVersion, String bond, List<String> bonds, BondOrder order)
    {
        /** Every bond the request names, once each. */
        public List<String> named()
        {
            List<String> all = new ArrayList<>();
            if (bond != null)
            {
                all.add(bond);
            }
            if (bonds != null)
            {
                all.addAll(bonds);
            }
            return all.stream().distinct().toList();
        }
    }

    /** @param baseVersion the version the client was looking at; an undo over a changed session is refused */
    public record HistoryRequest(String sessionId, Long baseVersion)
    {
    }

    /**
     * @param baseVersion the version the client was looking at; a move over a changed session is refused
     * @param position how many edits to have in effect, from 0 (none) to the length of the history
     * @param discard whether to forget the edits after that point instead of keeping them to redo (optional, default false)
     */
    public record RewindRequest(String sessionId, Long baseVersion, Integer position, Boolean discard)
    {
    }
}
