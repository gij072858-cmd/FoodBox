package main

import (
	"log"

	"github.com/egoist/mygo"
	"github.com/egoist/mygo/plugins/updater/native"

	// Make Windows choose Simplified Chinese fonts for Han characters.
	_ "github.com/egoist/mygo/locales/zh-Hans"

	"github.com/gij072858-cmd/foodbox-go/internal/app"
)

func main() {
	mygo.Use(native.Plugin)
	if err := app.Run(); err != nil {
		log.Fatal(err)
	}
}
