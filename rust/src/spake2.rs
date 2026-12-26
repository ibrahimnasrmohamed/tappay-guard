//! Pure-Rust BoringSSL-compatible SPAKE2 over Ed25519 (spake25519.cc).
//! Bit-for-bit compatible with Android 11+ adbd wireless debugging pairing.

use crate::sha512::Sha512;

// Field prime p = 2^255 - 19 represented in radix 2^51 (5 limbs).
const MASK51: u64 = (1u64 << 51) - 1;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
struct Fe([u64; 5]);

impl Fe {
    const ZERO: Fe = Fe([0, 0, 0, 0, 0]);
    const ONE: Fe = Fe([1, 0, 0, 0, 0]);

    // d = -121665 / 121666 mod p
    const D: Fe = Fe([
        0x00034dca135978a3,
        0x0001a8283b156ebd,
        0x0005e7a26001c029,
        0x000739c663a03cbb,
        0x00052036cee2b6ff,
    ]);

    // 2 * d mod p
    const D2: Fe = Fe([
        0x00069b9426b2f159,
        0x00035050762add7a,
        0x0003cf44c0038052,
        0x0006738cc7407977,
        0x0002406d9dc56dff,
    ]);

    // sqrt(-1) = 2^((p-1)/4) mod p
    const SQRT_M1: Fe = Fe([
        0x00061b274a0ea0b0,
        0x0000d5a5fc8f189d,
        0x0007ef5e9cbd0c60,
        0x00078595a6804c9e,
        0x0002b8324804fc1d,
    ]);

    fn from_bytes(b: &[u8; 32]) -> Fe {
        let l0 = u64::from_le_bytes([b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7]]);
        let l1 = u64::from_le_bytes([b[6], b[7], b[8], b[9], b[10], b[11], b[12], b[13]]);
        let l2 = u64::from_le_bytes([b[12], b[13], b[14], b[15], b[16], b[17], b[18], b[19]]);
        let l3 = u64::from_le_bytes([b[19], b[20], b[21], b[22], b[23], b[24], b[25], b[26]]);
        let l4 = u64::from_le_bytes([b[24], b[25], b[26], b[27], b[28], b[29], b[30], b[31]]);
        Fe([
            l0 & MASK51,
            (l1 >> 3) & MASK51,
            (l2 >> 6) & MASK51,
            (l3 >> 1) & MASK51,
            (l4 >> 12) & MASK51,
        ])
    }

    fn reduce(&self) -> Fe {
        let mut h = self.0;
        for _ in 0..2 {
            let c0 = h[0] >> 51; h[0] &= MASK51; h[1] += c0;
            let c1 = h[1] >> 51; h[1] &= MASK51; h[2] += c1;
            let c2 = h[2] >> 51; h[2] &= MASK51; h[3] += c2;
            let c3 = h[3] >> 51; h[3] &= MASK51; h[4] += c3;
            let c4 = h[4] >> 51; h[4] &= MASK51; h[0] += c4 * 19;
        }
        // Conditional subtract p if h >= p
        let mut q = (h[0] + 19) >> 51;
        q = (h[1] + q) >> 51;
        q = (h[2] + q) >> 51;
        q = (h[3] + q) >> 51;
        q = (h[4] + q) >> 51;

        h[0] += 19 * q;
        let c0 = h[0] >> 51; h[0] &= MASK51; h[1] += c0;
        let c1 = h[1] >> 51; h[1] &= MASK51; h[2] += c1;
        let c2 = h[2] >> 51; h[2] &= MASK51; h[3] += c2;
        let c3 = h[3] >> 51; h[3] &= MASK51; h[4] += c3;
        h[4] &= MASK51;
        Fe(h)
    }

    fn to_bytes(&self) -> [u8; 32] {
        let h = self.reduce().0;
        let mut out = [0u8; 32];
        let mut bits: u128 = 0;
        let mut bit_count: usize = 0;
        let mut idx = 0usize;
        for &limb in &h {
            bits |= (limb as u128) << bit_count;
            bit_count += 51;
            while bit_count >= 8 && idx < 32 {
                out[idx] = (bits & 0xFF) as u8;
                bits >>= 8;
                bit_count -= 8;
                idx += 1;
            }
        }
        if idx < 32 {
            out[idx] = (bits & 0xFF) as u8;
        }
        out
    }

    fn is_zero(&self) -> bool {
        self.to_bytes().iter().all(|&b| b == 0)
    }

    fn is_negative(&self) -> bool {
        (self.to_bytes()[0] & 1) == 1
    }

    fn add(&self, o: &Fe) -> Fe {
        Fe([
            self.0[0] + o.0[0],
            self.0[1] + o.0[1],
            self.0[2] + o.0[2],
            self.0[3] + o.0[3],
            self.0[4] + o.0[4],
        ])
        .reduce()
    }

    fn sub(&self, o: &Fe) -> Fe {
        // Add 2*p before subtracting to stay non-negative
        let a = self.reduce().0;
        let b = o.reduce().0;
        let p0 = (1u64 << 51) - 19;
        let pm = (1u64 << 51) - 1;
        Fe([
            a[0] + 2 * p0 - b[0],
            a[1] + 2 * pm - b[1],
            a[2] + 2 * pm - b[2],
            a[3] + 2 * pm - b[3],
            a[4] + 2 * pm - b[4],
        ])
        .reduce()
    }

    fn neg(&self) -> Fe {
        Fe::ZERO.sub(self)
    }

    fn mul(&self, o: &Fe) -> Fe {
        let a = self.0;
        let b = o.0;
        let a0 = a[0] as u128; let a1 = a[1] as u128; let a2 = a[2] as u128; let a3 = a[3] as u128; let a4 = a[4] as u128;
        let b0 = b[0] as u128; let b1 = b[1] as u128; let b2 = b[2] as u128; let b3 = b[3] as u128; let b4 = b[4] as u128;

        let b1_19 = b1 * 19;
        let b2_19 = b2 * 19;
        let b3_19 = b3 * 19;
        let b4_19 = b4 * 19;

        let mut t0 = a0 * b0 + a1 * b4_19 + a2 * b3_19 + a3 * b2_19 + a4 * b1_19;
        let mut t1 = a0 * b1 + a1 * b0    + a2 * b4_19 + a3 * b3_19 + a4 * b2_19;
        let mut t2 = a0 * b2 + a1 * b1    + a2 * b0    + a3 * b4_19 + a4 * b3_19;
        let mut t3 = a0 * b3 + a1 * b2    + a2 * b1    + a3 * b0    + a4 * b4_19;
        let mut t4 = a0 * b4 + a1 * b3    + a2 * b2    + a3 * b1    + a4 * b0;

        let m = MASK51 as u128;
        t1 += t0 >> 51; t0 &= m;
        t2 += t1 >> 51; t1 &= m;
        t3 += t2 >> 51; t2 &= m;
        t4 += t3 >> 51; t3 &= m;
        t0 += (t4 >> 51) * 19; t4 &= m;
        t1 += t0 >> 51; t0 &= m;

        Fe([t0 as u64, t1 as u64, t2 as u64, t3 as u64, t4 as u64])
    }

    fn sq(&self) -> Fe {
        self.mul(self)
    }

    fn pow2k(&self, k: usize) -> Fe {
        let mut r = *self;
        for _ in 0..k {
            r = r.sq();
        }
        r
    }

    /// Computes self^(p-2) mod p
    fn inv(&self) -> Fe {
        let t0 = self.sq();
        let t1 = t0.pow2k(2);
        let t1 = self.mul(&t1);
        let t0 = t0.mul(&t1);
        let t2 = t0.sq();
        let t1 = t1.mul(&t2);
        let t2 = t1.pow2k(5);
        let t1 = t2.mul(&t1);
        let t2 = t1.pow2k(10);
        let t2 = t2.mul(&t1);
        let t3 = t2.pow2k(20);
        let t2 = t3.mul(&t2);
        let t2 = t2.pow2k(10);
        let t1 = t2.mul(&t1);
        let t2 = t1.pow2k(50);
        let t2 = t2.mul(&t1);
        let t3 = t2.pow2k(100);
        let t2 = t3.mul(&t2);
        let t2 = t2.pow2k(50);
        let t1 = t2.mul(&t1);
        let t1 = t1.pow2k(5);
        t1.mul(&t0)
    }

    /// Computes self^((p + 3) / 8) = self^(2^252 - 2) mod p
    fn pow_p_plus_3_div_8(&self) -> Fe {
        // 2^252 - 2 = (2^250 - 1) * 4 + 2
        let t0 = self.sq();           // ^2
        let t1 = t0.pow2k(2).mul(self); // ^9
        let t2 = t1.mul(&t0);         // ^11
        let t3 = t2.sq().mul(&t1);    // ^31 = 2^5 - 1
        let t4 = t3.pow2k(5).mul(&t3); // 2^10 - 1
        let t5 = t4.pow2k(10).mul(&t4); // 2^20 - 1
        let t6 = t5.pow2k(20).mul(&t5); // 2^40 - 1
        let t7 = t6.pow2k(10).mul(&t4); // 2^50 - 1
        let t8 = t7.pow2k(50).mul(&t7); // 2^100 - 1
        let t9 = t8.pow2k(100).mul(&t8); // 2^200 - 1
        let t10 = t9.pow2k(50).mul(&t7); // 2^250 - 1
        t10.pow2k(2).mul(&t0) // (2^250 - 1)*4 + 2 = 2^252 - 2
    }
}

#[derive(Clone, Copy, Debug)]
struct ExtPoint {
    x: Fe,
    y: Fe,
    z: Fe,
    t: Fe,
}

impl ExtPoint {
    const IDENTITY: ExtPoint = ExtPoint {
        x: Fe::ZERO,
        y: Fe::ONE,
        z: Fe::ONE,
        t: Fe::ZERO,
    };

    fn from_affine(x: Fe, y: Fe) -> Self {
        ExtPoint {
            x,
            y,
            z: Fe::ONE,
            t: x.mul(&y),
        }
    }

    fn neg(&self) -> Self {
        ExtPoint {
            x: self.x.neg(),
            y: self.y,
            z: self.z,
            t: self.t.neg(),
        }
    }

    fn add(&self, o: &ExtPoint) -> ExtPoint {
        let a = self.y.sub(&self.x).mul(&o.y.sub(&o.x));
        let b = self.y.add(&self.x).mul(&o.y.add(&o.x));
        let c = self.t.mul(&Fe::D2).mul(&o.t);
        let d = self.z.add(&self.z).mul(&o.z);
        let e = b.sub(&a);
        let f = d.sub(&c);
        let g = d.add(&c);
        let h = b.add(&a);
        ExtPoint {
            x: e.mul(&f),
            y: g.mul(&h),
            z: f.mul(&g),
            t: e.mul(&h),
        }
    }

    fn sub(&self, o: &ExtPoint) -> ExtPoint {
        self.add(&o.neg())
    }

    fn scalar_mul(&self, scalar_le: &[u8]) -> ExtPoint {
        let mut acc = ExtPoint::IDENTITY;
        let mut cur = *self;
        for &byte in scalar_le {
            for bit in 0..8 {
                if ((byte >> bit) & 1) == 1 {
                    acc = acc.add(&cur);
                }
                cur = cur.add(&cur);
            }
        }
        acc
    }

    fn encode(&self) -> [u8; 32] {
        let z_inv = self.z.inv();
        let x = self.x.mul(&z_inv);
        let y = self.y.mul(&z_inv);
        let mut out = y.to_bytes();
        if x.is_negative() {
            out[31] |= 0x80;
        }
        out
    }

    fn decode(enc: &[u8; 32]) -> Option<ExtPoint> {
        let mut copy = *enc;
        let sign = (copy[31] & 0x80) != 0;
        copy[31] &= 0x7F;

        // Check y < p (p in LE is [0xed, 0xff, ..., 0xff, 0x7f])
        let p_le: [u8; 32] = [
            0xed, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff,
            0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff,
            0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff,
            0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0x7f,
        ];
        for i in (0..32).rev() {
            if copy[i] < p_le[i] {
                break;
            }
            if copy[i] > p_le[i] || i == 0 {
                return None;
            }
        }

        let y = Fe::from_bytes(&copy);
        let y2 = y.sq();
        let u = y2.sub(&Fe::ONE);
        let v = Fe::D.mul(&y2).add(&Fe::ONE);
        let x2 = u.mul(&v.inv());

        let mut x = x2.pow_p_plus_3_div_8();
        if x.sq().to_bytes() != x2.to_bytes() {
            x = x.mul(&Fe::SQRT_M1);
            if x.sq().to_bytes() != x2.to_bytes() {
                return None;
            }
        }
        if x.is_zero() && sign {
            return None;
        }
        if x.is_negative() != sign {
            x = x.neg();
        }
        let pt = ExtPoint::from_affine(x, y);
        if !pt.is_on_curve() {
            return None;
        }
        Some(pt)
    }

    fn is_on_curve(&self) -> bool {
        let z_inv = self.z.inv();
        let x = self.x.mul(&z_inv);
        let y = self.y.mul(&z_inv);
        let x2 = x.sq();
        let y2 = y.sq();
        let lhs = y2.sub(&x2);
        let rhs = Fe::ONE.add(&Fe::D.mul(&x2).mul(&y2));
        lhs.to_bytes() == rhs.to_bytes()
    }
}

// Compressed Ed25519 points for B, BoringSSL M, and BoringSSL N.
const BASE_B_ENC: [u8; 32] = [
    0x58, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66,
    0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66,
    0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66,
    0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66, 0x66,
];

// BoringSSL spake25519.cc exact M and N points (compressed little-endian y | sign(x)).
const BORING_M_ENC: [u8; 32] = [
    0x5a, 0xda, 0x7e, 0x4b, 0xf6, 0xdd, 0xa9, 0xfd,
    0xd6, 0xd9, 0x63, 0x70, 0x74, 0x2d, 0x0b, 0x3b,
    0x13, 0x32, 0x3d, 0x99, 0xb0, 0x3c, 0x99, 0x86,
    0x50, 0x05, 0x3b, 0x2e, 0x64, 0xf7, 0xc9, 0x2e,
];

const BORING_N_ENC: [u8; 32] = [
    0x10, 0x6b, 0x5c, 0x75, 0x38, 0xc9, 0x89, 0xa2,
    0x69, 0xd0, 0x5c, 0x29, 0x8d, 0xb0, 0x0b, 0xf9,
    0xd9, 0x9d, 0x92, 0x0e, 0x55, 0x70, 0x31, 0x4c,
    0x6a, 0x98, 0x70, 0xb4, 0x0e, 0xf3, 0xc3, 0x78,
];

// Subgroup order L = 2^252 + 27742317777372353535851937790883648493 (LE bytes)
const ORDER_L: [u8; 32] = [
    0xed, 0xd3, 0xf5, 0x5c, 0x1a, 0x63, 0x12, 0x58,
    0xd6, 0x9c, 0xf7, 0xa2, 0xde, 0xf9, 0xde, 0x14,
    0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
    0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10,
];

/// Simple exact 512-bit unsigned integer mod L (little-endian 64-byte input -> 32-byte LE scalar < L).
fn reduce_mod_l(input64: &[u8; 64]) -> [u8; 32] {
    let mut rem = [0u8; 33]; // up to 257 bits
    for bit_idx in (0..512).rev() {
        // rem <<= 1
        let mut carry = (input64[bit_idx / 8] >> (bit_idx % 8)) & 1;
        for b in rem.iter_mut() {
            let next = (*b >> 7) & 1;
            *b = (*b << 1) | carry;
            carry = next;
        }
        // if rem >= ORDER_L, rem -= ORDER_L
        if ge_order_l(&rem) {
            sub_order_l(&mut rem);
        }
    }
    let mut out = [0u8; 32];
    out.copy_from_slice(&rem[..32]);
    out
}

fn ge_order_l(rem: &[u8; 33]) -> bool {
    if rem[32] != 0 {
        return true;
    }
    for i in (0..32).rev() {
        if rem[i] > ORDER_L[i] {
            return true;
        }
        if rem[i] < ORDER_L[i] {
            return false;
        }
    }
    true
}

fn sub_order_l(rem: &mut [u8; 33]) {
    let mut borrow: i16 = 0;
    for i in 0..32 {
        let d = (rem[i] as i16) - (ORDER_L[i] as i16) - borrow;
        if d < 0 {
            rem[i] = (d + 256) as u8;
            borrow = 1;
        } else {
            rem[i] = d as u8;
            borrow = 0;
        }
    }
    rem[32] = ((rem[32] as i16) - borrow) as u8;
}

fn add_le_33(a: &mut [u8; 33], b: &[u8; 33]) {
    let mut carry: u16 = 0;
    for i in 0..33 {
        let s = (a[i] as u16) + (b[i] as u16) + carry;
        a[i] = (s & 0xFF) as u8;
        carry = s >> 8;
    }
}

fn shl_33(src: &[u8; 32], shift: u32) -> [u8; 33] {
    let mut out = [0u8; 33];
    let mut carry: u16 = 0;
    for i in 0..32 {
        let v = ((src[i] as u16) << shift) | carry;
        out[i] = (v & 0xFF) as u8;
        carry = v >> 8;
    }
    out[32] = (carry & 0xFF) as u8;
    out
}

pub struct Spake25519 {
    is_alice: bool,
    my_name: Vec<u8>,
    their_name: Vec<u8>,
    private_key: [u8; 33],
    password_scalar: [u8; 33],
    password_hash: [u8; 64],
    my_msg: [u8; 32],
}

impl Spake25519 {
    pub fn new(is_alice: bool, my_name: &[u8], their_name: &[u8]) -> Self {
        Self {
            is_alice,
            my_name: my_name.to_vec(),
            their_name: their_name.to_vec(),
            private_key: [0u8; 33],
            password_scalar: [0u8; 33],
            password_hash: [0u8; 64],
            my_msg: [0u8; 32],
        }
    }

    /// Generates the 32-byte SPAKE2 public message using caller-provided CSPRNG 64 bytes.
    pub fn generate_msg(&mut self, password: &[u8], rand64: &[u8; 64]) -> Result<[u8; 32], String> {
        let base_b = ExtPoint::decode(&BASE_B_ENC).ok_or("Invalid B")?;
        let pt_m = ExtPoint::decode(&BORING_M_ENC).ok_or("Invalid M")?;
        let pt_n = ExtPoint::decode(&BORING_N_ENC).ok_or("Invalid N")?;

        // 1) Ephemeral private key: (LE(rand64) mod L) << 3
        let priv_mod = reduce_mod_l(rand64);
        self.private_key = shl_33(&priv_mod, 3);

        // 2) password_hash = SHA-512(password)
        self.password_hash = Sha512::digest(password);

        // 3) password_scalar = (LE(password_hash) mod L) + BoringSSL 3-bit cofactor hack
        let w_mod = reduce_mod_l(&self.password_hash);
        let mut w = [0u8; 33];
        w[..32].copy_from_slice(&w_mod);
        if (w_mod[0] & 1) != 0 {
            let mut l1 = [0u8; 33];
            l1[..32].copy_from_slice(&ORDER_L);
            add_le_33(&mut w, &l1);
        }
        if (w_mod[0] & 2) != 0 {
            add_le_33(&mut w, &shl_33(&ORDER_L, 1));
        }
        if (w_mod[0] & 4) != 0 {
            add_le_33(&mut w, &shl_33(&ORDER_L, 2));
        }
        self.password_scalar = w;

        // 4) P* = priv * B + w * (M if Alice else N)
        let p = base_b.scalar_mul(&self.private_key);
        let mask_base = if self.is_alice { pt_m } else { pt_n };
        let mask = mask_base.scalar_mul(&self.password_scalar);
        let p_star = p.add(&mask);

        self.my_msg = p_star.encode();
        Ok(self.my_msg)
    }

    /// Processes peer's 32-byte SPAKE2 message and returns the 64-byte shared key material.
    pub fn process_msg(&self, their_msg: &[u8]) -> Result<[u8; 64], String> {
        if their_msg.len() != 32 {
            return Err("Invalid SPAKE2 message length".to_string());
        }
        let mut their_arr = [0u8; 32];
        their_arr.copy_from_slice(their_msg);

        let q_star = ExtPoint::decode(&their_arr)
            .ok_or_else(|| "Peer SPAKE2 point is not on Ed25519".to_string())?;
        let pt_m = ExtPoint::decode(&BORING_M_ENC).ok_or("Invalid M")?;
        let pt_n = ExtPoint::decode(&BORING_N_ENC).ok_or("Invalid N")?;

        // Q = Q* - w * (N if Alice else M)
        let peer_mask = (if self.is_alice { pt_n } else { pt_m }).scalar_mul(&self.password_scalar);
        let q = q_star.sub(&peer_mask);

        // K = priv * Q
        let dh = q.scalar_mul(&self.private_key);
        let dh_encoded = dh.encode();

        let mut sha = Sha512::new();
        if self.is_alice {
            update_len_prefixed(&mut sha, &self.my_name);
            update_len_prefixed(&mut sha, &self.their_name);
            update_len_prefixed(&mut sha, &self.my_msg);
            update_len_prefixed(&mut sha, &their_arr);
        } else {
            update_len_prefixed(&mut sha, &self.their_name);
            update_len_prefixed(&mut sha, &self.my_name);
            update_len_prefixed(&mut sha, &their_arr);
            update_len_prefixed(&mut sha, &self.my_msg);
        }
        update_len_prefixed(&mut sha, &dh_encoded);
        update_len_prefixed(&mut sha, &self.password_hash);
        Ok(sha.finalize())
    }

    pub fn self_verify_constants() -> bool {
        ExtPoint::decode(&BASE_B_ENC).is_some()
            && ExtPoint::decode(&BORING_M_ENC).is_some()
            && ExtPoint::decode(&BORING_N_ENC).is_some()
    }
}

fn update_len_prefixed(sha: &mut Sha512, data: &[u8]) {
    sha.update(&(data.len() as u64).to_le_bytes());
    sha.update(data);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn constants_are_valid_ed25519_points() {
        assert!(Spake25519::self_verify_constants());
        let b = ExtPoint::decode(&BASE_B_ENC).unwrap();
        let m = ExtPoint::decode(&BORING_M_ENC).unwrap();
        let n = ExtPoint::decode(&BORING_N_ENC).unwrap();
        assert_eq!(b.encode(), BASE_B_ENC);
        assert_eq!(m.encode(), BORING_M_ENC);
        assert_eq!(n.encode(), BORING_N_ENC);
    }

    #[test]
    fn alice_bob_handshake_matches_and_mismatch_fails() {
        let mut alice = Spake25519::new(true, b"adb pair client\0", b"adb pair server\0");
        let mut bob = Spake25519::new(false, b"adb pair server\0", b"adb pair client\0");

        let rand_a = [0x17u8; 64];
        let rand_b = [0x42u8; 64];
        let pw = b"482915+tls-export-keying-material";

        let msg_a = alice.generate_msg(pw, &rand_a).unwrap();
        let msg_b = bob.generate_msg(pw, &rand_b).unwrap();

        let key_a = alice.process_msg(&msg_b).unwrap();
        let key_b = bob.process_msg(&msg_a).unwrap();
        assert_eq!(key_a, key_b);

        // Wrong password must diverge
        let mut mallory = Spake25519::new(false, b"adb pair server\0", b"adb pair client\0");
        let msg_m = mallory.generate_msg(b"000000+tls-export-keying-material", &rand_b).unwrap();
        let key_a_bad = alice.process_msg(&msg_m).unwrap();
        let key_m = mallory.process_msg(&msg_a).unwrap();
        assert_ne!(key_a_bad, key_m);
    }
}
