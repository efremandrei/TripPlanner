const fs = require("node:fs");
const vm = require("node:vm");
const assert = require("node:assert/strict");
const test = require("node:test");

test("A saved invitation updates the list once without erasing the trip draft", async () => {
  const source = fs.readFileSync(__dirname + "/web/app.js", "utf8");
  const list = { querySelectorAll: () => [] };
  const context = {
    document: { getElementById: id => id === "pending-invites" ? list : {} },
    FormData: class { get(key) { return key === "email" ? "guest@gmail.com" : "editor"; } },
    window: { location: { search: "" } }
  };
  vm.runInNewContext(source.replace("  start();", `
    api = async () => ({id: "i", email: "guest@gmail.com", role: "editor"});
    toast = () => {};
    Object.assign(globalThis, {state, invitePerson});
  `), context);
  const trip = {id:"t", pendingInvites:[]};
  Object.assign(context.state, {selectedId:"t", trips:[trip], draft:{title:"Unsaved"}});
  const button = {};
  let resets = 0;
  const event = {preventDefault(){}, currentTarget:{querySelector:()=>button, reset(){resets++;}}};
  await Promise.all([context.invitePerson(event), context.invitePerson(event)]);
  assert.equal(resets, 1);
  await context.invitePerson(event);
  assert.equal(trip.pendingInvites.length, 1);
  assert.match(list.innerHTML, /guest@gmail.com · Read and write/);
  assert.match(list.innerHTML, /Cancel invite/);
  assert.equal(context.state.draft.title, "Unsaved");
  assert.equal(button.disabled, false);
});
