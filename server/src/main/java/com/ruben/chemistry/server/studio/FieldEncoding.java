package com.ruben.chemistry.server.studio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Base64;

final class FieldEncoding
{
    private FieldEncoding()
    {
    }

    /** Encodes values as little-endian float32 in base64. */
    static String encode(float[] values)
    {
        ByteBuffer bytes = ByteBuffer.allocate(values.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (float value : values)
        {
            bytes.putFloat(value);
        }
        return Base64.getEncoder().encodeToString(bytes.array());
    }

    /** The least value. */
    static double least(float[] values)
    {
        double least = Double.MAX_VALUE;
        for (float value : values)
        {
            least = Math.min(least, value);
        }
        return least;
    }

    /** The greatest value. */
    static double greatest(float[] values)
    {
        double greatest = -Double.MAX_VALUE;
        for (float value : values)
        {
            greatest = Math.max(greatest, value);
        }
        return greatest;
    }
}
