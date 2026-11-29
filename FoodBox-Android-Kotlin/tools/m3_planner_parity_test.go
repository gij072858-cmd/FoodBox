package sichu

import (
    "encoding/json"
    "os"
    "path/filepath"
    "testing"
    "time"
)

// Uses the desktop's own testInput/testRecipes fixtures without changing its source files.
func TestAndroidM3PlannerFixtures(t *testing.T) {
    scenarios := []string{"default","halal","vegetarian","peanut","gout","acute","custom","oneBowl","safe","explore","stock","recent","twoMeals"}
    rows := make([]any,0,len(scenarios))
    recipes := make([]map[string]any,0)
    for _, r := range testRecipes() {
        b,_ := json.Marshal(r); var row map[string]any; json.Unmarshal(b,&row); row["id"] = r.ID; recipes = append(recipes,row)
    }
    for _, name := range scenarios {
        in := testInput()
        switch name {
        case "halal": in.Profile.Restrictions = "halal"
        case "vegetarian": in.Profile.Restrictions = "vegetarian"
        case "peanut": in.Profile.Allergens = "peanut"
        case "gout": in.Profile.HealthTags = "gout"
        case "acute": in.Profile.HealthTags = "gout"; in.Profile.HealthStages = `{"gout":"goutAcute"}`
        case "custom": in.Style = StyleCustom; in.Counts = Counts{Mains:2,Vegs:1}
        case "oneBowl": in.Style = StyleOneBowl
        case "safe": in.ExploreRatio = 0; in.Favorites = map[int64]bool{2:true,5:true,8:true}
        case "explore": in.ExploreRatio = 1; in.Favorites = map[int64]bool{2:true,5:true,8:true}
        case "stock": in.Stock = map[string]bool{"鸡胸肉":true,"黑胡椒":true,"青菜":true}
        case "recent": in.LastCooked = map[int64]time.Time{1:in.Now.Add(-24*time.Hour),5:in.Now.Add(-24*time.Hour)}
        case "twoMeals": in.Meals = []string{"午餐","晚餐"}
        }
        plan,err := Plan(in); if err != nil {t.Fatal(name,err)}
        ids := []int64{}; for _,m := range plan.Meals {for _,d := range m.Dishes {ids = append(ids,d.RecipeID)}}
        rows = append(rows,map[string]any{"name":name,"ids":ids})
    }
    b,err := json.MarshalIndent(map[string]any{"recipes":recipes,"scenarios":rows},"","  "); if err != nil {t.Fatal(err)}
    if err := os.WriteFile(filepath.Join(os.Getenv("FOODBOX_M3_INTEROP"),"planner-go.json"),b,0644);err != nil {t.Fatal(err)}
}
