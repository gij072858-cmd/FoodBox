// Injected with go test -overlay: the desktop repository remains read-only.
package backup_test

import (
    "context"
    "encoding/json"
    "os"
    "path/filepath"
    "reflect"
    "testing"

    "github.com/gij072858-cmd/foodbox-go/internal/data/backup"
    "github.com/gij072858-cmd/foodbox-go/internal/data/sqlite"
)

func TestAndroidM3RoundTrip(t *testing.T) {
    dir := os.Getenv("FOODBOX_M3_INTEROP")
    if dir == "" { t.Fatal("FOODBOX_M3_INTEROP is required") }
    ctx := context.Background()
    store, err := sqlite.Open(ctx, filepath.Join(t.TempDir(), "interop.db"))
    if err != nil { t.Fatal(err) }
    defer store.Close()
    if err := store.Migrate(ctx); err != nil { t.Fatal(err) }
    original, err := backup.ReadFile(filepath.Join(dir, "android-v3.json"))
    if err != nil { t.Fatal(err) }
    if err := backup.Import(ctx, store, original); err != nil { t.Fatal(err) }
    returned, err := backup.Export(ctx, store, "go-interop")
    if err != nil { t.Fatal(err) }
    // JSON normalizes integer representations on both sides before semantic comparison.
    a, _ := json.Marshal(original.Tables); b, _ := json.Marshal(returned.Tables)
    var left, right any
    json.Unmarshal(a, &left); json.Unmarshal(b, &right)
    if !reflect.DeepEqual(left, right) { t.Fatalf("cross-platform field mismatch:\n%s\n%s", a,b) }
    if err := backup.WriteFile(filepath.Join(dir,"go-v3.json"),returned); err != nil { t.Fatal(err) }
}
