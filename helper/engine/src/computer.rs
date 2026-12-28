//! What this computer has: enough to say honestly whether a local model fits.

use std::path::Path;

use sysinfo::{Disks, MemoryRefreshKind, RefreshKind, System};

/// Zero when the system does not tell: then no local model is offered.
pub fn memory() -> u64 {
    let what = RefreshKind::nothing().with_memory(MemoryRefreshKind::nothing().with_ram());
    System::new_with_specifics(what).map_or(0, |system| system.total_memory())
}

/// Free bytes on the disk that holds this folder, even when the folder itself is not there yet.
pub fn free_space(folder: &Path) -> Option<u64> {
    let real = folder.ancestors().find_map(|dir| std::fs::canonicalize(dir).ok())?;
    Disks::new_with_refreshed_list()
        .ok()?
        .iter()
        .filter(|disk| real.starts_with(disk.mount_point()) || same_drive(&real, disk.mount_point()))
        .max_by_key(|disk| disk.mount_point().as_os_str().len())
        .map(|disk| disk.available_space())
}

/// Windows writes a full path as `\\?\C:\…` and a disk as `C:\`.
fn same_drive(path: &Path, mount: &Path) -> bool {
    path.to_str().and_then(|path| path.strip_prefix(r"\\?\")).is_some_and(|plain| Path::new(plain).starts_with(mount))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn this_computer_has_memory_and_a_disk() {
        assert!(memory() > 1 << 30);
        let dir = tempfile::tempdir().unwrap();
        assert!(free_space(&dir.path().join("not/there/yet")).unwrap() > 0);
    }
}
