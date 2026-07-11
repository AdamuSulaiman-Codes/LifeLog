package com.achlys20.LifeLog.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;

@Service
public class CloudinaryService {

    private final Cloudinary cloudinary;

    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    // Returns the actual public HTTPS URL — unlike the Supabase private-bucket
    // design, a Cloudinary URL is meant to be used directly, no signed-URL step.
    // "resource_type: auto" lets Cloudinary detect image vs raw document itself,
    // since this one method now handles both photos and generic documents.
    public String upload(byte[] fileBytes, String publicId) {
        try {
            Map<?, ?> result = cloudinary.uploader().upload(
                    fileBytes,
                    ObjectUtils.asMap("public_id", publicId, "resource_type", "auto")
            );
            return (String) result.get("secure_url");
        } catch (IOException e) {
            throw new IllegalStateException("Cloudinary upload failed: " + e.getMessage(), e);
        }
    }
}