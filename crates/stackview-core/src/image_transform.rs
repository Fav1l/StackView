//! Deterministic, I/O-free image payload transforms.
//!
//! This first implementation ports the observed Lizi `v7` XOR stream cipher so
//! the same bytes are decoded on both UI platforms. It works on an in-memory
//! buffer and never guesses keys or algorithms.

/// Description of the Lizi v7 header convention: only the first `encrypted_bytes`
/// of a response are XORed with an xorshift32 keystream seeded by the response
/// metadata. Values above the payload length are clamped.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct V7Header {
    pub seed: u32,
    pub encrypted_bytes: usize,
}

/// Apply the symmetric v7 transform in place.
///
/// The transform is an involution: applying it twice restores the payload.
pub fn transform_v7_in_place(payload: &mut [u8], header: V7Header) {
    let mut state = header.seed;
    let len = payload.len().min(header.encrypted_bytes);
    for byte in &mut payload[..len] {
        state ^= state << 13;
        state ^= state >> 17;
        state ^= state << 5;
        *byte ^= (state & 0xff) as u8;
    }
}

/// Convenience helper for callers that own a full payload buffer.
pub fn transform_v7(payload: &mut [u8], seed: u32, encrypted_bytes: usize) {
    transform_v7_in_place(
        payload,
        V7Header {
            seed,
            encrypted_bytes,
        },
    );
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn known_keystream_prefix() {
        // xorshift32(13, 17, 5) with seed 1 emits this byte sequence.
        let mut buf = vec![0u8; 16];
        transform_v7(&mut buf, 1, 16);
        assert_eq!(
            buf,
            [
                0x21, 0x01, 0xc5, 0x4f, 0xd1, 0xd0, 0x1a, 0xb2, 0x25, 0x74, 0xcb, 0x37, 0x8a, 0xae,
                0xf5, 0xb1
            ]
        );
    }

    #[test]
    fn matches_the_cross_language_reference_vector() {
        let mut payload = [0u8, 1, 2, 3, 4, 5, 6, 7];
        transform_v7(&mut payload, 0xFFFF_FFFF, 4);
        assert_eq!(payload, [0x1f, 0xfe, 0x41, 0xd9, 4, 5, 6, 7]);
    }

    #[test]
    fn transform_is_involutive_and_length_bounded() {
        let original: Vec<u8> = (0..=255).collect();
        let mut payload = original.clone();
        transform_v7(&mut payload, 0xDEAD_BEEF, 64);
        assert_ne!(&payload[..64], &original[..64]);
        assert_eq!(&payload[64..], &original[64..]);
        transform_v7(&mut payload, 0xDEAD_BEEF, 64);
        assert_eq!(payload, original);
    }

    #[test]
    fn zero_seed_is_a_noop() {
        let original = vec![1u8, 2, 3, 4];
        let mut payload = original.clone();
        transform_v7(&mut payload, 0, 1024);
        assert_eq!(payload, original);
    }
}
