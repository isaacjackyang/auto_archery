//! Stateless decisions. The Android owner scopes event history to one active round.
//! No JNI references are retained and the ABI only carries primitive values.
use std::ffi::c_void;

fn duplicate(dx: f32, dy: f32, elapsed_ms: i64) -> bool {
    (0..=1800).contains(&elapsed_ms) && dx * dx + dy * dy <= 0.105 * 0.105
}

#[no_mangle]
pub extern "system" fn Java_com_autoarchery_app_domain_SessionCore_duplicate(
    _: *mut c_void,
    _: *mut c_void,
    dx: f32,
    dy: f32,
    elapsed_ms: i64,
) -> u8 {
    duplicate(dx, dy, elapsed_ms) as u8
}

// An end contains at most six entries. Each byte holds a score, X flag and approval flag.
// Totals are returned as four unsigned bytes, least significant first.
fn tally(mut rows: u64) -> i32 {
    let mut result = 0;
    for _ in 0..6 {
        let item = rows as u8;
        rows >>= 8;
        let value = i32::from(item & 15);
        if item & 32 != 0 && value <= 10 {
            result += value + (1 << 8);
            if value == 10 {
                result += 1 << 16;
                if item & 16 != 0 {
                    result += 1 << 24;
                }
            }
        }
    }
    result
}

#[no_mangle]
pub extern "system" fn Java_com_autoarchery_app_domain_SessionCore_totals(
    _: *mut c_void,
    _: *mut c_void,
    rows: i64,
) -> i32 {
    tally(rows as u64)
}

fn allowed(count: i32, capacity: i32, pending: i32, action: i32) -> bool {
    if !matches!(capacity, 3 | 6)
        || !(0..=capacity).contains(&count)
        || !(0..=count).contains(&pending)
    {
        return false;
    }
    match action {
        0 => count < capacity,                  // append
        1 => pending == 0 && count == capacity, // ordinary close
        2 => pending == 0 && count > 0,         // explicitly close early
        3 => pending == 0,                      // finish, including an empty trailing round
        _ => false,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_autoarchery_app_domain_SessionCore_allowed(
    _: *mut c_void,
    _: *mut c_void,
    count: i32,
    capacity: i32,
    pending: i32,
    action: i32,
) -> u8 {
    allowed(count, capacity, pending, action) as u8
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn repeat_burst_and_distinct_events() {
        assert!(duplicate(0.01, -0.07, 200));
        assert!(!duplicate(0.3, 0.0, 150));
        assert!(!duplicate(0.0, 0.0, 2000));
        assert!(!duplicate(f32::NAN, 0., 0));
    }
    #[test]
    fn provisional_scores_do_not_count() {
        assert_eq!(tally(0x3a_2a_09_20), 0x01020314);
        assert_eq!(tally(0x1a_0a_00), 0);
        assert_eq!(tally(0x3a3a_3a3a_3a3a), 0x0606063c);
    }
    #[test]
    fn every_capacity_and_review_combination() {
        for n in [3, 6] {
            for i in 0..=n {
                for p in 0..=i {
                    assert_eq!(allowed(i, n, p, 0), i < n);
                    assert_eq!(allowed(i, n, p, 1), i == n && p == 0);
                    assert_eq!(allowed(i, n, p, 2), i > 0 && p == 0);
                    assert_eq!(allowed(i, n, p, 3), p == 0);
                }
            }
        }
        assert!(!allowed(7, 6, 0, 0));
    }
}
