// Run with node tools/test_transfer_roll.js. Exercise the shipped inline filter.
const assert = require("node:assert/strict");
const html = require("node:fs").readFileSync(__dirname + "/../transfer/src/main/assets/web/index.html", "utf8");
const js = html.split("<script>")[1].split("</script>")[0];
new Function(js);
const filter = js.slice(js.indexOf("const rollId ="), js.indexOf("/** What to copy"));
const select = {
  replaceChildren(first) {this.items=[first];this.value="";},
  add(item) {this.items.push(item);}, setAttribute() {}
};
const photos = ["a","b","a","a"].map((id,i)=>({
  name:"GC_ROLL_"+id.repeat(32)+"_0"+i+".jpg",storage:i===3?"internal":"sd"
}));
photos.push({name:"GC_PRINT_a.jpg",storage:"sd"});
const selected = new Set([1]);
const api = new Function("$","Option","photos","selected",`
  const T={}, L={}; let storage="sd",lastClicked=1; function render(){}
  ${filter}
  return {buildRollFilter, visible, change(){storage="internal";buildRollFilter();}};
`)(()=>select,function(text,value){this.value=value;},photos,selected);
api.buildRollFilter();
assert.equal(select.items.length,3);
assert.equal(api.visible().length,4);
select.value="a".repeat(32);
selected.add(2);
select.onchange();
assert.equal(selected.size,0);
assert.deepEqual(api.visible(),[photos[0],photos[2]]);
api.change();
assert.deepEqual(api.visible(),[photos[3]]);
console.log("Transfer roll filter passed");
