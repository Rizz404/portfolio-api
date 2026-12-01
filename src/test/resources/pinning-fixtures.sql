-- Pin 30 lebih dulu, lalu 10: 10 harus tampil paling atas karena pinned_at-nya paling baru.
UPDATE projects SET pinned = true, pinned_at = '2026-03-01T00:00:00Z' WHERE id = 30;
UPDATE projects SET pinned = true, pinned_at = '2026-03-02T00:00:00Z' WHERE id = 10;
