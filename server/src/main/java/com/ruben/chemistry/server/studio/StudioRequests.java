package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.server.molecule.Camera;
import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Quaternion;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Client request payloads; {@code baseVersion} is the version the client was looking at, and {@code commit} defaults to true. */
public final class StudioRequests
{
    private StudioRequests()
    {
    }

    /** @param conformers how many to embed if it has no shape yet; default one */
    public record OpenRequest(String moleculeId, Integer conformers)
    {
    }

    public record ResyncRequest(String sessionId, Long sinceVersion)
    {
    }

    /** @param smiles read as written */
    public record SubmitRequest(String sessionId, Long baseVersion, String smiles)
    {
    }

    /** @param atoms each with only the fields that change */
    public record PatchRequest(String sessionId, Long baseVersion, Boolean commit, List<AtomPatch> atoms)
    {
    }

    /** @param position in ångström */
    public record AtomPatch(String id, Vec3 position)
    {
    }

    /**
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
     * @param target in ångström
     * @param fov vertical, in degrees
     * @param roll about the viewing direction, in degrees
     */
    public record CameraRequest(String sessionId, Vec3 position, Vec3 target, Double fov, Double roll)
    {
        /** @throws IllegalArgumentException if any of it is missing */
        public Camera camera()
        {
            if (fov == null || roll == null)
            {
                throw new IllegalArgumentException("position, target, fov and roll are required");
            }
            return new Camera(position, target, fov, roll);
        }
    }

    /** @param locked {@code true} to lock, {@code false} to unlock */
    public record LockRequest(String sessionId, Long baseVersion, List<String> atoms, Boolean locked)
    {
    }

    public record OptimiseRequest(String sessionId, Long baseVersion)
    {
    }

    /**
     * @param model default {@link ChargeModels#DEFAULT} if absent
     * @param multiplicity absent for the lowest the electron count allows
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
     * @param model {@code rhf}, {@code uhf} or {@code rohf}; {@code mulliken} or absent for the automatic choice
     * @param fragments each molecule as an atom of it; absent or empty for the whole session as one
     * @param multiplicities by an atom of each molecule, or the empty string for the whole session; absent entries use the lowest the electron count allows
     */
    public record OrbitalsRequest(String sessionId, String model, List<String> fragments, Map<String, Integer> multiplicities)
    {
    }

    public record InteractionRequest(String sessionId, String model, Map<String, Integer> multiplicities)
    {
    }

    /**
     * @param fragment an atom of the molecule; absent for the whole session
     * @param multiplicity absent for the lowest the electron count allows
     */
    public record GridRequest(String sessionId, String model, String fragment, Integer multiplicity)
    {
    }

    /**
     * @param axis {@code x}, {@code y} or {@code z}, which the plane is perpendicular to
     * @param position 0 to 1 along the molecule's box in that axis
     */
    public record PlaneRequest(String sessionId, String model, String fragment, Integer multiplicity, String axis, Double position)
    {
    }

    /** @param field one of {@link WavefunctionScheduler#SCALAR_FIELDS} */
    public record ScalarFieldRequest(String sessionId, String field, String model, String fragment, Integer multiplicity)
    {
    }

    /**
     * @param spin {@code restricted}, {@code alpha} or {@code beta}
     * @param orbital counting from the lowest in energy at zero
     */
    public record FieldTarget(String fragment, String spin, Integer orbital)
    {
    }

    /** @param kind only {@code orbital} is supported */
    public record FieldRequest(String sessionId, String kind, String model, List<FieldTarget> targets, Map<String, Integer> multiplicities)
    {
    }

    public record CancelOptimiseRequest(String sessionId)
    {
    }

    /**
     * @param length in ångström
     * @param hold the bond atom to leave where it is; none held if absent
     */
    public record BondLengthRequest(String sessionId, Long baseVersion, String bond, Double length, String hold, Boolean commit)
    {
    }

    /**
     * @param angle in degrees
     * @param hold the bond atom whose side stays where it is; none held if absent
     */
    public record BondTorsionRequest(String sessionId, Long baseVersion, String bond, String from, String to, Double angle, String hold, Boolean commit)
    {
    }

    /**
     * @param angle in degrees
     * @param hold {@code from} or {@code to}, whose side stays where it is; none held if absent
     */
    public record AngleRequest(String sessionId, Long baseVersion, String centre, String from, String to, Double angle, String hold, Boolean commit)
    {
    }

    /**
     * @param element unchanged if absent
     * @param charge 0 for none; unchanged if absent
     * @param isotope 0 for natural abundance; unchanged if absent
     */
    public record AtomSetRequest(String sessionId, Long baseVersion, String atom, String element, Integer charge, Integer isotope)
    {
    }

    /**
     * @param attach the atom to bond to; if absent {@code position} is required, and if present without it the server places the atom
     * @param order default single
     * @param position in ångström in the molecule's own frame
     */
    public record AtomAddRequest(String sessionId, Long baseVersion, String element, String attach, BondOrder order, Vec3 position)
    {
    }

    /** @param hydrogens whether to also delete each hydrogen bonded only to a deleted atom; default false */
    public record AtomDeleteRequest(String sessionId, Long baseVersion, List<String> atoms, Boolean hydrogens)
    {
    }

    public record AtomFillRequest(String sessionId, Long baseVersion, List<String> atoms)
    {
    }

    /** @param order default single */
    public record BondAddRequest(String sessionId, Long baseVersion, String first, String second, BondOrder order)
    {
    }

    public record BondDeleteRequest(String sessionId, Long baseVersion, List<String> bonds)
    {
    }

    /**
     * @param bond optional if {@code bonds} names them
     * @param bonds optional if {@code bond} names one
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

    public record HistoryRequest(String sessionId, Long baseVersion)
    {
    }

    /**
     * @param position how many edits to have in effect, from 0 to the length of the history
     * @param discard whether to forget the edits after that point; default false
     */
    public record RewindRequest(String sessionId, Long baseVersion, Integer position, Boolean discard)
    {
    }
}
