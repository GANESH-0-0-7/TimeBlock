import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import * as client from "../../api/client";
import { Register } from "./AuthPages";

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

const fill = (label: string, value: string) => fireEvent.input(screen.getByLabelText(label), { target: { value } });

describe("registration form", () => {
  it("shows validation errors and does not call the API", async () => {
    const post = vi.spyOn(client, "post");
    render(<MemoryRouter><Register /></MemoryRouter>);
    fill("Username", "a"); fill("Email", "bad"); fill("Password", "short");
    fireEvent.click(screen.getByRole("button", { name: "Register" }));
    expect(await screen.findByText("Use at least 10 characters")).toBeTruthy();
    expect(screen.getByText("Enter a valid email address")).toBeTruthy();
    expect(post).not.toHaveBeenCalled();
  });

  it("submits valid values and shows server errors", async () => {
    const post = vi.spyOn(client, "post").mockRejectedValue(new Error("Username is taken"));
    render(<MemoryRouter><Register /></MemoryRouter>);
    fill("Username", "ganesh"); fill("Email", "g@example.test"); fill("Password", "a-long-password");
    fireEvent.click(screen.getByRole("button", { name: "Register" }));
    expect(await screen.findByText("Username is taken")).toBeTruthy();
    await waitFor(() => expect(post).toHaveBeenCalledWith("/auth/register", { username: "ganesh", email: "g@example.test", password: "a-long-password" }));
  });
});
